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
 *
 * 2026-12-12 晚：原来的指令写着「单次最多 3 条，每条不超过 30 字」，等于把模型的回复
 * 硬压成短句——洛卡反馈「感情浓度掉了」，这个字数上限是重要嫌疑。现在改成纯排版约定：
 * 不设字数上限，明确「宁可不分条，也不要把一句话切碎、把情绪细节压掉」。
 */
object BubbleSplitTransformer : InputMessageTransformer {

    override suspend fun transform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        val display = ctx.settings.displaySetting
        if (!display.bubbleSplitEnabled) return messages

        // 翻译分离模式（原文+译文同一气泡）本来就不分条：这时候还注入分条指令，
        // 模型会按分条规格把话说短，而且【分】会原样留在气泡里。
        if (ctx.assistant.enableTranslationSplit) return messages

        // 不再使用任何分隔符：模型直接换行，一行就是一条消息。
        // 这样正文里干干净净，用户在编辑框里看到的就是正常的句子。
        val injection = buildString {
            append("\n\n<multi_bubble>")
            append("想换口气、或者要把不同的事分开说的时候，就换一行——一行就是一条消息。")
            append("一条消息只装一口气，长短跟着情绪走：想多说就多写几行，不想分就写成一整段。")
            append("不要在正文里写任何标记符号、占位符或者分隔符，也不要为了凑条数硬拆句子。")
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
