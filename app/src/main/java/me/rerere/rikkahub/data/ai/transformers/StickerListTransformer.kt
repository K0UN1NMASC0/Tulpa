package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.getQuickMessagesOfAssistant
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.QuickMessage
import me.rerere.rikkahub.utils.StickerTags

/**
 * 表情包白名单自动注入转换器
 *
 * 从助手绑定的快捷消息中提取所有含"表情包:"格式的条目，
 * 自动生成白名单并注入到 system prompt 末尾，
 * 使 AI 知道当前可用的表情包 ID 列表。
 *
 * 这样用户添加新表情包时，只需在快捷消息中添加，
 * 不需要再手动更新提示词中的表情包列表。
 */
object StickerListTransformer : InputMessageTransformer {

    /**
     * 按「当前助手绑定的快捷消息」生成表情包白名单注入文本（含前导空行）。
     * 没有任何可用表情包时返回 null。
     *
     * 独立成函数给主动消息 worker 复用：主动消息不走正常聊天的输入转换管线，
     * 但必须看到同一份白名单，才不会凭空编造不存在/不可发送的表情包。
     */
    fun buildStickerListInjection(settings: Settings, assistant: Assistant): String? =
        buildStickerListInjection(settings.getQuickMessagesOfAssistant(assistant))

    /** 纯函数重载：直接根据快捷消息列表生成白名单注入文本，便于单测。 */
    fun buildStickerListInjection(quickMessages: List<QuickMessage>): String? {
        if (quickMessages.isEmpty()) return null

        // 从快捷消息里提取（标题, 表情包 ID）——标题是给人看的名字，ID 是发送时写的那个
        val stickers = quickMessages.mapNotNull { qm ->
            val id = StickerTags.firstRef(qm.content)?.id ?: return@mapNotNull null
            qm.title.trim().ifEmpty { id } to id
        }.distinctBy { it.second }

        if (stickers.isEmpty()) return null

        // 构建注入文本
        // 2026-12-12 晚：别用「只能…不能编造」这种命令口吻，改成「想发就从这里挑」。
        // 2026-12-13：带上标题，让模型知道每张图是什么梗，不用再手动维护一份目录提示词
        val stickerList = stickers.joinToString("、") { (title, id) ->
            title.ifEmpty { id }
        }
        return "\n\n<sticker_list>可用表情包（想发就写【表情包:名字】，名字从下面这些里挑）: $stickerList</sticker_list>"
    }

    override suspend fun transform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        val injection = buildStickerListInjection(ctx.settings, ctx.assistant) ?: return messages

        // 注入到第一条 SYSTEM 消息末尾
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
