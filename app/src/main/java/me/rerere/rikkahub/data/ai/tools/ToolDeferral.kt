package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.ToolLoadingPolicy

/**
 * MCP 工具按需加载（省 token）
 *
 * 背景：每轮请求都要为每个工具带上完整 schema。MCP 服务器一多，光 schema 就能占掉上万 token，
 * 而其中绝大多数工具这轮根本用不到。
 *
 * 做法：当 MCP 工具数量超过阈值时，只下发「索引」——每个工具一行（名字 + 截断后的描述），
 * 模型真正需要某个工具时调用 `load_tools` 激活，下一步就会带上它的完整 schema。
 *
 * 只处理名字以 `mcp__` 开头的工具；内置工具永远全量下发，行为不变。
 */
class ToolDeferral(
    private val policy: ToolLoadingPolicy = ToolLoadingPolicy.AUTO,
    private val threshold: Int = DEFAULT_THRESHOLD,
) {
    /** 本次生成里已经被模型激活的工具名 */
    private val activated = linkedSetOf<String>()

    /**
     * 计算本次请求要下发的工具集合。
     *
     * 不需要按需加载时原样返回 [allTools]（与改造前完全一致）。
     */
    fun select(allTools: List<Tool>): List<Tool> {
        if (policy == ToolLoadingPolicy.FULL) return allTools
        val mcpTools = allTools.filter { it.name.startsWith(MCP_PREFIX) }
        if (mcpTools.isEmpty()) return allTools
        if (policy == ToolLoadingPolicy.AUTO && mcpTools.size <= threshold) return allTools

        val deferred = mcpTools.filterNot { it.name in activated }
        if (deferred.isEmpty()) return allTools

        val alwaysOn = allTools.filterNot { it.name.startsWith(MCP_PREFIX) }
        val resident = mcpTools.filter { it.name in activated }
        val deferredNames = deferred.mapTo(mutableSetOf()) { it.name }
        return alwaysOn + resident + loadTools(deferred, deferredNames)
    }

    /** 生成 `load_tools` 这个元工具；索引通过它的 systemPrompt 注入系统提示词 */
    private fun loadTools(deferred: List<Tool>, deferredNames: Set<String>): Tool = Tool(
        name = LOAD_TOOLS_NAME,
        description = "加载 MCP 工具的完整 schema。参数 names 取索引里的工具名，可一次传多个。",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put(
                        "names",
                        buildJsonObject {
                            put("type", "array")
                            put("description", "MCP 工具索引中的完整工具名")
                            put("items", buildJsonObject { put("type", "string") })
                        },
                    )
                },
                required = listOf("names"),
            )
        },
        systemPrompt = { _, _ -> buildIndexPrompt(deferred) },
        execute = { args -> activate(args, deferredNames) },
    )

    private fun buildIndexPrompt(deferred: List<Tool>): String = buildString {
        appendLine()
        appendLine("[MCP 工具索引] 下列工具的 schema 暂未加载，直接调用会失败，需先调用 $LOAD_TOOLS_NAME：")
        deferred.forEach { tool ->
            append("- ")
            append(tool.name)
            append(" | ")
            append(tool.description.replace(WHITESPACE, " ").trim().take(INDEX_DESCRIPTION_LIMIT))
            appendLine()
        }
        append("需要其中某个工具时，调用 $LOAD_TOOLS_NAME([\"工具名\"])，下一步即可正常调用。")
    }

    private suspend fun activate(args: JsonElement, deferredNames: Set<String>): List<UIMessagePart> {
        val requested = (args as? JsonObject)
            ?.get("names")
            ?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
            .orEmpty()

        val loaded = mutableListOf<String>()
        val unknown = mutableListOf<String>()
        requested.forEach { name ->
            when {
                name in deferredNames -> if (activated.add(name)) loaded += name
                else -> unknown += name
            }
        }

        val text = buildString {
            if (loaded.isEmpty()) {
                append("没有加载任何工具。")
            } else {
                append("已加载：")
                append(loaded.joinToString("、"))
                append("。下一步可以调用它们。")
            }
            if (unknown.isNotEmpty()) {
                append("未找到：")
                append(unknown.joinToString("、"))
                append("（请使用索引里给出的完整名字）。")
            }
        }
        return listOf(UIMessagePart.Text(text))
    }

    companion object {
        const val LOAD_TOOLS_NAME: String = "load_tools"
        private const val MCP_PREFIX: String = "mcp__"
        private const val DEFAULT_THRESHOLD: Int = 12
        private const val INDEX_DESCRIPTION_LIMIT: Int = 120
        private val WHITESPACE = Regex("\\s+")
    }
}
