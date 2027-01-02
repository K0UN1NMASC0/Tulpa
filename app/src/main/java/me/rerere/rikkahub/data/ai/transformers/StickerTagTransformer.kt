package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.utils.StickerTags

/**
 * 生成结束后把模型输出的表情包标签统一成入库格式 `【表情包:名字】`。
 *
 * 这样流式阶段由渲染层做兜底归一化，完成后数据库里存的是同一种格式，
 * 之后无论是重新编辑、重新发送还是再次渲染都不会再看到 `[[SEND_EMOJI: ...]]` 原文。
 */
object StickerTagTransformer : OutputMessageTransformer {
    override suspend fun onGenerationFinish(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        return messages.map { message ->
            if (message.role != MessageRole.ASSISTANT) return@map message
            val normalizedParts = message.parts.map { part ->
                if (part is UIMessagePart.Text) {
                    val normalized = StickerTags.normalize(part.text)
                    if (normalized == part.text) part else part.copy(text = normalized)
                } else {
                    part
                }
            }
            val normalizedTranslation = message.translation?.let(StickerTags::normalize)
            if (normalizedParts == message.parts && normalizedTranslation == message.translation) {
                message
            } else {
                message.copy(parts = normalizedParts, translation = normalizedTranslation)
            }
        }
    }
}
