package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.getQuickMessagesOfAssistant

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

    // 匹配快捷消息中的【表情包:xxx】或 (表情包:xxx) 旧格式，提取 xxx 部分
    private val stickerPattern = Regex("""[（(【]\s*表情包[:：]\s*(.+?)\s*[）)】]""")

    /**
     * 从匹配到的原始内容中提取纯 ID（去掉 |URL 部分）。
     * 例: "亲亲" → "亲亲", "新表情|https://example.com/img.png" → "新表情"
     */
    private fun extractPureId(raw: String): String {
        val pipeIndex = raw.indexOf('|')
        return if (pipeIndex > 0) raw.substring(0, pipeIndex).trim() else raw
    }

    override suspend fun transform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        val quickMessages = ctx.settings.getQuickMessagesOfAssistant(ctx.assistant)
        if (quickMessages.isEmpty()) return messages

        // 从快捷消息里提取（标题, 表情包 ID）——标题是给人看的名字，ID 是发送时写的那个
        val stickers = quickMessages.mapNotNull { qm ->
            stickerPattern.find(qm.content)?.groupValues?.getOrNull(1)
                ?.let { extractPureId(it) }
                ?.let { id -> qm.title.trim().ifEmpty { id } to id }
        }.distinctBy { it.second }

        if (stickers.isEmpty()) return messages

        // 构建注入文本
        // 2026-12-12 晚：别用「只能…不能编造」这种命令口吻，改成「想发就从这里挑」。
        // 2026-12-13：带上标题，让模型知道每张图是什么梗，不用再手动维护一份目录提示词
        val stickerList = stickers.joinToString("、") { (title, id) ->
            if (title == id) id else "$title=$id"
        }
        val injection = "\n\n<sticker_list>可用表情包（左边是名字，等号后面是发送时写的 ID；想发就写【表情包:ID】）: $stickerList</sticker_list>"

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
