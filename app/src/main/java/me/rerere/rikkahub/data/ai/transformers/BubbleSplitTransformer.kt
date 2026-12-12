package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart

/**
 * 多气泡分条指令注入转换器
 *
 * 开关打开时，往第一条 SYSTEM 消息末尾追加一句分条指令，告诉模型用分隔符分条。
 * 注入位置与 [StickerListTransformer] 一致（SYSTEM 末尾）：
 * Claude 的 cache_control 断点覆盖整个 system 段，所以放进这里不会每轮都失效，
 * 只有用户切换开关的那一轮会重建一次缓存。
 *
 * 开关关闭时原样返回 messages —— 等价于这个转换器不存在。
 */
object BubbleSplitTransformer : InputMessageTransformer {

    private const val MAX_SEGMENTS = 3
    private const val MAX_CHARS_PER_SEGMENT = 30

    override suspend fun transform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        val display = ctx.settings.displaySetting
        if (!display.bubbleSplitEnabled) return messages

        // 分隔符可能是空串（用户误删），此时用默认值兜底
        val separator = display.bubbleSplitSeparator.ifBlank { "【分】" }
        val injection = buildString {
            append("\n\n<multi_bubble>")
            append("多气泡模式：回复较长时用 $separator 分条；")
            append("单次最多 $MAX_SEGMENTS 条，每条不超过 $MAX_CHARS_PER_SEGMENT 字，")
            append("语气连贯，不要编号，不要加标题。")
            append("</multi_bubble>")
        }

        var injected = false
        return messages.map { msg ->
            if (!injected && msg.role == MessageRole.SYSTEM) {
                injected = true
                val currentText = msg.parts
                    .filterIsInstance<UIMessagePart.Text>()
                    .joinToString("\n") { it.text }
                msg.copy(
                    parts = listOf(
                        UIMessagePart.Text(currentText + injection)
                    )
                )
            } else {
                msg
            }
        }
    }
}
