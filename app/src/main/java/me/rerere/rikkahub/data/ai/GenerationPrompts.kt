package me.rerere.rikkahub.data.ai

import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.rikkahub.data.model.AssistantMemory
import me.rerere.rikkahub.utils.ConversationMemory
import me.rerere.rikkahub.utils.JsonInstantPretty

internal fun buildMemoryPrompt(memories: List<AssistantMemory>) =
    buildString {
        appendLine()
        // 2026-12-12 晚：别把记忆写成「数据表」。洛卡反馈过，一旦框成资料，回复就变冷。
        append("（下面是你记得的事，带上 id 只是方便你以后改。想提就提，用不着逐条背出来。）")
        appendLine()
        val json = buildJsonArray {
            memories.forEach { memory ->
                add(buildJsonObject {
                    put("id", memory.id)
                    put("content", memory.content)
                })
            }
        }
        append(JsonInstantPretty.encodeToString(json))
        appendLine()
    }

/**
 * 每轮可能变化、但不该打断 system/tools/历史前缀的上下文。
 * 由 GenerationHandler 追加到本次请求最后一条用户消息的末尾（只改请求副本）。
 */
internal fun buildVolatilePromptContext(
    memories: List<AssistantMemory>,
    enableMemory: Boolean,
    conversationMemorySummary: String?,
    runtimeModeInstruction: String?,
): String {
    val blocks = buildList {
        if (enableMemory) {
            add(buildMemoryPrompt(memories = memories).trim('\n'))
        }
        val memoryBlock = ConversationMemory.buildSystemBlock(conversationMemorySummary.orEmpty())
        if (memoryBlock.isNotEmpty()) add(memoryBlock)
        if (!runtimeModeInstruction.isNullOrBlank()) add(runtimeModeInstruction.trim())
    }
    return if (blocks.isEmpty()) "" else blocks.joinToString(separator = "\n\n", prefix = "\n\n")
}
