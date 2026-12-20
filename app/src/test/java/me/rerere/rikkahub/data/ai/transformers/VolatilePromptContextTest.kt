package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.buildVolatilePromptContext
import me.rerere.rikkahub.data.model.AssistantMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolatilePromptContextTest {
    private fun message(role: MessageRole, text: String) = UIMessage(
        role = role,
        parts = listOf(UIMessagePart.Text(text)),
    )

    private fun textOf(message: UIMessage): String =
        message.parts.filterIsInstance<UIMessagePart.Text>().joinToString("") { it.text }

    private fun context(memory: String, summary: String = "她说今天想听我唱歌。", runtime: String? = "线下见面中。") =
        buildVolatilePromptContext(
            memories = listOf(AssistantMemory(id = 7, content = memory)),
            enableMemory = true,
            conversationMemorySummary = summary,
            runtimeModeInstruction = runtime,
        )

    @Test
    fun `memory summary and runtime instruction stay together in order`() {
        val context = context("她喜欢酒心巧克力。")

        assertTrue(context.startsWith("\n\n"))
        val memoryIndex = context.indexOf("她喜欢酒心巧克力")
        val summaryIndex = context.indexOf("她说今天想听我唱歌")
        val runtimeIndex = context.indexOf("线下见面中")
        assertTrue(memoryIndex >= 0 && summaryIndex > memoryIndex && runtimeIndex > summaryIndex)
    }

    @Test
    fun `volatile context is appended to latest user message after history`() {
        val system = message(MessageRole.SYSTEM, "stable system prompt")
        val firstUser = message(MessageRole.USER, "第一句")
        val assistant = message(MessageRole.ASSISTANT, "上一句回答")
        val latestUser = message(MessageRole.USER, "最新一句")

        val result = listOf(system, firstUser, assistant, latestUser)
            .appendDynamicContext(context("她喜欢酒心巧克力。"))

        assertEquals(system, result[0])
        assertEquals(firstUser, result[1])
        assertEquals(assistant, result[2])
        assertEquals(latestUser, result[3].copy(parts = listOf(UIMessagePart.Text("最新一句"))))
        assertTrue(textOf(result[3]).startsWith("最新一句\n\n"))
        assertTrue(textOf(result[3]).contains("她喜欢酒心巧克力"))
        assertTrue(textOf(result[3]).contains("她说今天想听我唱歌"))
        assertTrue(textOf(result[3]).endsWith("线下见面中。"))
    }

    @Test
    fun `changing recalled memories leaves system and previous history untouched`() {
        val system = message(MessageRole.SYSTEM, "stable system prompt")
        val earlier = listOf(
            message(MessageRole.USER, "第一句"),
            message(MessageRole.ASSISTANT, "上一句回答"),
        )
        val latestUser = message(MessageRole.USER, "最新一句")

        val first = (listOf(system) + earlier + latestUser)
            .appendDynamicContext(context("她喜欢酒心巧克力。"))
        val second = (listOf(system) + earlier + latestUser)
            .appendDynamicContext(context("她今天换了新耳钉。"))

        assertEquals(system, first[0])
        assertEquals(system, second[0])
        assertEquals(earlier, first.subList(1, 3))
        assertEquals(earlier, second.subList(1, 3))
        assertEquals(textOf(first[1]), textOf(second[1]))
        assertFalse(textOf(second.last()).contains("她喜欢酒心巧克力"))
        assertTrue(textOf(second.last()).contains("她今天换了新耳钉"))
    }

    @Test
    fun `disabled memory is omitted but summary and runtime still follow the user text`() {
        val context = buildVolatilePromptContext(
            memories = listOf(AssistantMemory(id = 1, content = "不应出现")),
            enableMemory = false,
            conversationMemorySummary = "摘要",
            runtimeModeInstruction = null,
        )

        assertFalse(context.contains("不应出现"))
        assertTrue(context.contains("摘要"))
        assertFalse(context.contains("线下见面中"))
    }
}
