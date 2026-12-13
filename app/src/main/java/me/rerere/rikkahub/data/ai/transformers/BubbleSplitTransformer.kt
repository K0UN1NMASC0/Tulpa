package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.ui.UIMessage

/**
 * 多气泡分条：现在**不往 system 里注入任何东西**。
 *
 * 历史：早期版本让模型用分隔符【分】分条，后来又改成「一行一条消息」的指令。
 * 两者都会污染正文排版——模型为了遵守规则把每句话都断行，看起来就"很怪"。
 *
 * 2026-12-13 参考 orangechat 的做法：分条纯粹是展示层的事，
 * 由 [me.rerere.rikkahub.utils.BubbleSplit] 按模型自然输出的换行去切，
 * 代码块/表格自动保护。这个转换器保留下来只是为了兼容旧配置，行为是恒等变换。
 */
object BubbleSplitTransformer : InputMessageTransformer {

    override suspend fun transform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> = messages
}
