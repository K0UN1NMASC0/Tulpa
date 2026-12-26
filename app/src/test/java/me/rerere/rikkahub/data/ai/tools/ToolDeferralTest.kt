package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import me.rerere.ai.core.Tool
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.ToolLoadingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MCP 工具按需加载的单元测试。
 * 重点验证：工具少时行为不变、超过阈值时只发索引、load_tools 能激活、内置工具永不被延迟。
 */
class ToolDeferralTest {

    private fun tool(name: String) = Tool(
        name = name,
        description = "desc of $name",
        execute = { emptyList<UIMessagePart>() },
    )

    private fun mcpTools(count: Int) = (1..count).map { tool("mcp__srv__tool$it") }

    @Test
    fun `full policy keeps every tool`() {
        val all = mcpTools(30)
        val selected = ToolDeferral(ToolLoadingPolicy.FULL).select(all)
        assertEquals(all.map { it.name }, selected.map { it.name })
    }

    @Test
    fun `auto policy keeps schemas below threshold`() {
        val all = mcpTools(5)
        val selected = ToolDeferral(ToolLoadingPolicy.AUTO, threshold = 12).select(all)
        assertEquals(all.map { it.name }, selected.map { it.name })
        assertFalse(selected.any { it.name == ToolDeferral.LOAD_TOOLS_NAME })
    }

    @Test
    fun `auto policy defers mcp tools above threshold`() {
        val all = mcpTools(20)
        val selected = ToolDeferral(ToolLoadingPolicy.AUTO, threshold = 12).select(all)
        assertTrue(selected.any { it.name == ToolDeferral.LOAD_TOOLS_NAME })
        assertEquals(1, selected.size) // 只剩 load_tools
    }

    @Test
    fun `builtin tools are never deferred`() {
        val all = listOf(tool("workspace_read"), tool("web_search")) + mcpTools(20)
        val selected = ToolDeferral(ToolLoadingPolicy.AUTO, threshold = 12).select(all)
        assertTrue(selected.any { it.name == "workspace_read" })
        assertTrue(selected.any { it.name == "web_search" })
        assertTrue(selected.any { it.name == ToolDeferral.LOAD_TOOLS_NAME })
    }

    @Test
    fun `index prompt lists deferred tool names`() {
        val deferral = ToolDeferral(ToolLoadingPolicy.AUTO, threshold = 12)
        val selected = deferral.select(mcpTools(20))
        val loadTools = selected.first { it.name == ToolDeferral.LOAD_TOOLS_NAME }
        val prompt = loadTools.systemPrompt(Model(), emptyList())
        assertTrue(prompt.contains("mcp__srv__tool1"))
        assertTrue(prompt.contains("mcp__srv__tool20"))
        assertTrue(prompt.contains("load_tools"))
    }

    @Test
    fun `load_tools activates requested schemas`() = kotlinx.coroutines.runBlocking {
        val deferral = ToolDeferral(ToolLoadingPolicy.AUTO, threshold = 12)
        val all = mcpTools(20)
        val first = deferral.select(all)
        val loadTools = first.first { it.name == ToolDeferral.LOAD_TOOLS_NAME }

        val args: JsonElement = Json.parseToJsonElement("""{"names":["mcp__srv__tool3"]}""")
        loadTools.execute(args)

        val second = deferral.select(all)
        assertTrue(second.any { it.name == "mcp__srv__tool3" })
    }

    @Test
    fun `unknown names do not activate anything`() = kotlinx.coroutines.runBlocking {
        val deferral = ToolDeferral(ToolLoadingPolicy.AUTO, threshold = 12)
        val all = mcpTools(20)
        val loadTools = deferral.select(all).first { it.name == ToolDeferral.LOAD_TOOLS_NAME }
        val args: JsonElement = Json.parseToJsonElement("""{"names":["nope"]}""")
        loadTools.execute(args)
        val second = deferral.select(all)
        assertFalse(second.any { it.name == "nope" })
        assertTrue(second.any { it.name == ToolDeferral.LOAD_TOOLS_NAME })
    }

    @Test
    fun `on demand policy defers even a single mcp tool`() {
        val all = mcpTools(1)
        val selected = ToolDeferral(ToolLoadingPolicy.ON_DEMAND).select(all)
        assertTrue(selected.any { it.name == ToolDeferral.LOAD_TOOLS_NAME })
    }
}
