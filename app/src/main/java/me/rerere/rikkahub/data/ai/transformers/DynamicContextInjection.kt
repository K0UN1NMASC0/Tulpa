package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart

/**
 * Append request-scoped context (current time, weather, retrieved memories, ...)
 * to the latest user message instead of the system prompt.
 *
 * Prompt caches (DeepSeek/OpenAI/Gemini automatic prefix caching and Claude's
 * explicit breakpoints) reuse the largest unchanged prefix. Keeping the system
 * prompt, tool definitions and completed history stable while putting dynamic
 * content at the tail of the latest user message makes that prefix reusable.
 *
 * The append happens on a request-local copy; stored conversation messages are
 * never mutated. If there is no user message (e.g. a tool-only continuation),
 * fall back to the system message so the context is not silently dropped.
 */
internal fun List<UIMessage>.appendDynamicContext(context: String): List<UIMessage> {
    if (context.isBlank()) return this
    val targetIndex = indexOfLast { it.role == MessageRole.USER }
        .takeIf { it >= 0 }
        ?: indexOfLast { it.role == MessageRole.SYSTEM }
    if (targetIndex < 0) return this
    return mapIndexed { index, message ->
        if (index == targetIndex) message.appendText(context) else message
    }
}

private fun UIMessage.appendText(context: String): UIMessage {
    // Merge into the last Text part when possible: some OpenAI-compatible
    // providers (e.g. DeepSeek) only accept a single text content item.
    val textIndex = parts.indexOfLast { it is UIMessagePart.Text }
    if (textIndex >= 0) {
        val text = parts[textIndex] as UIMessagePart.Text
        val newParts = parts.toMutableList().apply {
            this[textIndex] = text.copy(text = text.text + context)
        }
        return copy(parts = newParts)
    }
    return copy(parts = parts + UIMessagePart.Text(context))
}
