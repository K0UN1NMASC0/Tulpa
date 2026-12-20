package me.rerere.rikkahub.utils

/**
 * 会话长期记忆（压缩生成的“日记”）的纯逻辑，不依赖 Compose / Android，可直接单元测试。
 *
 * 背景：压缩生成的摘要以前是以 user 消息插回消息流的，会显示成用户气泡，模型也会当成
 * 用户真的说过的话。现在它只存成会话级隐藏字段 `Conversation.memorySummary`，
 * 生成时追加到 system prompt 尾部，聊天页不渲染。
 *
 * 设计约束：
 * - 摘要永远只有一份；再次压缩时让模型把“旧记忆 + 新日记”重写成一篇，而不是简单追加，
 *   旧的日常细节会在一次次的改写里逐渐淡忘，只留下仍有分量的部分；
 * - 旧摘要在下一次压缩时不会再作为消息进入模型，所以必须作为上下文显式交给模型重写；
 * - 注入块是纯静态文本：同一份摘要每次生成的 system 尾部完全一致，不破坏 prompt 缓存。
 */
object ConversationMemory {

    /**
     * 已有的长期记忆 + 本次新生成的日记，是否需要调用模型重写成一篇。
     *
     * 只有一段新日记、且之前没有记忆时，直接使用即可；其余情况都必须重写，
     * 否则旧记忆和新日记会变成两段并排的文字（用户需要手动删）。
     */
    fun needsRewrite(previous: String, newSummaries: List<String>): Boolean {
        val newCount = newSummaries.count { it.isNotBlank() }
        return newCount > 0 && (previous.isNotBlank() || newCount > 1)
    }

    /**
     * 不需要重写时直接落库的结果：只有一段新日记时取它；没有新日记时保留旧记忆。
     * 这里绝不把两段不同的日记首尾拼接。
     */
    fun directResult(previous: String, newSummaries: List<String>): String {
        return when {
            newSummaries.none { it.isNotBlank() } -> previous.trim()
            else -> newSummaries.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        }
    }

    /**
     * 把旧记忆与新日记交给模型，要求重写成一篇“会淡忘的记忆”。
     */
    fun buildRewritePrompt(
        previous: String,
        newSummaries: List<String>,
        targetTokens: Int,
        additionalContext: String = "",
    ): String {
        val newEntries = newSummaries
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")
        val extra = if (additionalContext.isNotBlank()) {
            "\nAdditional instructions from user: ${additionalContext.trim()}\n"
        } else {
            ""
        }
        val hasPrevious = previous.isNotBlank()
        val styleReference = if (hasPrevious) "existing memory" else "new diary entries"
        return buildString {
            appendLine(
                """
                You are maintaining one continuous long-term memory for a companion chat.
                Rewrite the existing memory and the new diary entries below into ONE memory.
                Do not append the new entries after the old text, do not keep two versions, and do not repeat the same event twice.
                Keep the same language, first-person diary voice and date/time heading style as the $styleReference.
                """.trimIndent()
            )
            appendLine()
            appendLine("How this memory should gradually fade, like a person forgetting over time:")
            appendLine("- Retell the old memory rather than copying it verbatim; each rewrite should make the oldest ordinary details a little shorter, softer and less specific.")
            appendLine("- Keep recent events vivid and concrete, with details and feelings.")
            appendLine("- Compress older events into brief impressions; merge repeated or overlapping events into one.")
            appendLine("- Let trivial older details disappear (small talk, meals, weather, passing moods, exact wording).")
            appendLine("- Preserve names, nicknames, promises, boundaries, shared habits, relationship milestones and strong emotions; never invent facts.")
            appendLine("- If an old detail is no longer worth remembering, omit it instead of keeping stale detail.")
            appendLine("- Output only the rewritten memory, with no explanation, labels or quotes. The result should read as one seamless diary, never as an old block followed by a new block.")
            appendLine("- Keep the whole result around $targetTokens tokens or less.")
            append(extra)
            appendLine()
            if (hasPrevious) {
                appendLine("<existing_memory>")
                appendLine(previous.trim())
                appendLine("</existing_memory>")
                appendLine()
            } else {
                appendLine("There is no existing memory yet; merge the new diary entries into one memory.")
                appendLine()
            }
            appendLine("<new_diary>")
            appendLine(newEntries)
            appendLine("</new_diary>")
        }.trimEnd()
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
