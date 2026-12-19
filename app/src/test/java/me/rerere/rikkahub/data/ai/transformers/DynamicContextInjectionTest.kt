package me.rerere.rikkahub.data.ai.transformers

import kotlinx.datetime.LocalDateTime
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicContextInjectionTest {
    private fun message(role: MessageRole, text: String) = UIMessage(
        role = role,
        parts = listOf(UIMessagePart.Text(text)),
    )

    private fun textOf(message: UIMessage): String =
        message.parts.filterIsInstance<UIMessagePart.Text>().joinToString("") { it.text }

    @Test
    fun `dynamic context is appended to latest user message only`() {
        val system = message(MessageRole.SYSTEM, "system prompt")
        val firstUser = message(MessageRole.USER, "first question")
        val assistant = message(MessageRole.ASSISTANT, "previous answer")
        val latestUser = message(MessageRole.USER, "latest question")

        val result = listOf(system, firstUser, assistant, latestUser)
            .appendDynamicContext("\n\n[Dynamic Context]")

        assertEquals(4, result.size)
        assertEquals(system, result[0])
        assertEquals(firstUser, result[1])
        assertEquals(assistant, result[2])
        assertEquals("latest question\n\n[Dynamic Context]", textOf(result[3]))
        assertEquals(1, result[3].parts.size)
    }

    @Test
    fun `blank context leaves messages untouched`() {
        val messages = listOf(message(MessageRole.USER, "hello"))
        assertSame(messages, messages.appendDynamicContext(""))
        assertSame(messages, messages.appendDynamicContext("   "))
    }

    @Test
    fun `no user message falls back to system message`() {
        val system = message(MessageRole.SYSTEM, "system prompt")
        val assistant = message(MessageRole.ASSISTANT, "assistant text")

        val result = listOf(system, assistant).appendDynamicContext("\n\n[ctx]")

        assertEquals("system prompt\n\n[ctx]", textOf(result[0]))
        assertEquals(assistant, result[1])
    }

    @Test
    fun `user message without text gets a trailing text part`() {
        val image = UIMessagePart.Image(url = "content://image")
        val user = UIMessage(role = MessageRole.USER, parts = listOf(image))

        val result = listOf(user).appendDynamicContext("\n\n[ctx]")

        assertEquals(2, result[0].parts.size)
        assertEquals(image, result[0].parts[0])
        assertEquals("\n\n[ctx]", (result[0].parts[1] as UIMessagePart.Text).text)
    }

    @Test
    fun `context merges into last text part while preserving other parts`() {
        val user = UIMessage(
            role = MessageRole.USER,
            parts = listOf(UIMessagePart.Text("hello"), UIMessagePart.Image(url = "content://image")),
        )

        val result = listOf(user).appendDynamicContext("\n\n[ctx]")

        assertEquals(2, result[0].parts.size)
        assertEquals("hello\n\n[ctx]", (result[0].parts[0] as UIMessagePart.Text).text)
        assertTrue(result[0].parts[1] is UIMessagePart.Image)
    }

    @Test
    fun `timestamp context does not touch system prompt`() {
        val system = message(MessageRole.SYSTEM, "system prompt")
        val user = message(MessageRole.USER, "hello")

        val result = appendCurrentTimeContext(
            messages = listOf(system, user),
            now = LocalDateTime(2026, 12, 19, 18, 30),
        )

        assertEquals(system, result[0])
        assertTrue(textOf(result[1]).startsWith("hello\n\n[Current Time: 2026-12-19 18:30"))
    }
}
