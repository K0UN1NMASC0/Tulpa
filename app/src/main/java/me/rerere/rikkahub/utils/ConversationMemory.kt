package me.rerere.rikkahub.utils

/**
 * 会话长期记忆（压缩生成的“日记”）的纯逻辑，不依赖 Compose / Android，可直接单元测试。
 *
 * 背景：压缩生成的摘要以前是以 user 消息插回消息流的，会显示成用户气泡，模型也会当成
 * 用户真的说过的话。现在它只存成会话级隐藏字段 `Conversation.memorySummary`，
 * 生成时追加到 system prompt 尾部，聊天页不渲染。
 *
 * 设计约束：
 * - 摘要永远只有一份，越新的内容追加在后面（按时间先后），合并后仍是一段连续日记；
 * - 旧摘要在下一次压缩时不会再作为消息进入模型，所以必须由这里显式拼回去，否则会丢记忆；
 * - 注入块是纯静态文本：同一份摘要每次生成的 system 尾部完全一致，不破坏 prompt 缓存。
 */
object ConversationMemory {

    /**
     * 合并「已有记忆」与「本次压缩新生成的日记」，按时间先后用空行连接。
     * 任一侧为空白时自动跳过，不会留下多余空行。
     */
    fun merge(previous: String, newSummaries: List<String>): String {
        val parts = buildList {
            if (previous.isNotBlank()) add(previous.trim())
            newSummaries.forEach { summary ->
                if (summary.isNotBlank()) add(summary.trim())
            }
        }
        return parts.joinToString("\n\n")
    }

    /**
     * 覆盖锚点：被总结消息里最大的真实时间戳（epoch millis）。
     * 0 表示这一批没有可用时间戳，调用方应保留旧锚点。
     */
    fun coveredAtOf(timestampsMs: List<Long>): Long = timestampsMs.maxOrNull() ?: 0L

    /**
     * 拼成注入 system prompt 尾部的记忆块。摘要为空时返回空串（调用方据此跳过注入）。
     *
     * 措辞原则（洛卡 2026-12-12：「加了格式以后感情浓度掉了」之后改的）：
     * - 不要用 <conversation_memory> 这类标签、不要出现「摘要 / 记忆 / 压缩」这些词，
     *   一旦把它框成「资料」，模型就会用整理资料的口吻说话；
     * - 不要写「不要提……」的禁令，禁令会被泛化成「少提过去」，反而更疏远；
     * - 开头点明「这是你自己的记忆」，结尾把话头拉回此刻，避免接着日记往下叙事；
     * - 整段尽量短，别让它在 system 尾部压过人格本身。
     */
    fun buildSystemBlock(summary: String): String {
        val body = summary.trim()
        if (body.isEmpty()) return ""
        return buildString {
            append("✿ 你记得的事")
            appendLine()
            append("这些是你自己的记忆，不是资料。想提就提，不想提也没关系。")
            appendLine()
            append(body)
            appendLine()
            append("（这些都是你亲历过的。现在，接着此刻的对话。）")
        }
    }
}
