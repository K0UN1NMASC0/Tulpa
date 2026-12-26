package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.ui.UIMessage
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 当前时间注入 Transformer。
 *
 * 追加到最新一条 USER 消息末尾而不是 system prompt，避免每分钟变化的
 * 时间文本破坏 system/tools/历史构成的前缀缓存。
 */
object TimestampInjectionTransformer : InputMessageTransformer {
    override suspend fun transform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        return appendCurrentTimeContext(messages)
    }
}

private val TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm (EEEE)")

internal fun appendCurrentTimeContext(
    messages: List<UIMessage>,
    now: LocalDateTime = LocalDateTime.now(),
): List<UIMessage> {
    val timeContext = "\n\n[Current Time: ${now.format(TIMESTAMP_FORMATTER)}]"
    return messages.appendDynamicContext(timeContext)
}
