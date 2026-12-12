package me.rerere.rikkahub.utils

/**
 * 多气泡分条的纯逻辑（不依赖 Compose / Android，可直接单元测试）。
 *
 * 设计约束：
 * - 只做「展示层」的文本切分，不改动 [me.rerere.ai.ui.UIMessagePart.Text] 本体；
 * - 分隔符按普通字符串处理，不是正则，因此 `【分】`、`|||` 这类字符都安全；
 * - 切不出 2 段以上时一律回退成「原文一段」，等价于没有开启分条。
 */
object BubbleSplit {

    /**
     * 按 [separator] 把一段回复切成多条短气泡。
     *
     * - [separator] 为空 → 原文返回
     * - 每段 trim，空段丢弃（避免空气泡）
     * - 有效段不足 2 → 返回原文（等价于关闭分条，保持与旧版逐字节一致的渲染）
     */
    fun split(text: String, separator: String): List<String> {
        if (separator.isEmpty() || text.isEmpty()) return listOf(text)
        val segments = text.split(separator)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return if (segments.size <= 1) listOf(text) else segments
    }

    /**
     * 判断某条消息是否允许分条。
     *
     * 规则（洛卡 2026-12-12 拍板）：只对「开关打开之后新生成」的消息分条，
     * 历史消息保持原样。
     *
     * @param messageCreatedAtMs 消息创建时间（epoch millis）
     * @param enabledSinceMs     开关最近一次被打开的时刻（epoch millis），0 表示从未开启
     */
    /** 旧版分隔符：历史消息里可能还留着，展示时顺手清掉。 */
    const val LEGACY_SEPARATOR = "【分】"

    /**
     * 新方案：模型直接换行，一行就是一条消息，正文里没有任何标记符号。
     * 历史消息里的旧分隔符先换成换行再切。
     */
    fun splitLines(text: String): List<String> {
        if (text.isBlank()) return listOf(text)
        // 代码块里有换行，整段别切
        if (text.contains("```")) return listOf(text.replace(LEGACY_SEPARATOR, " "))
        val cleaned = text.replace(LEGACY_SEPARATOR, "\n")
        val segments = cleaned.split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return if (segments.size <= 1) listOf(cleaned.trim()) else segments
    }

    fun isEligible(messageCreatedAtMs: Long, enabledSinceMs: Long): Boolean {
        if (enabledSinceMs <= 0L) return false
        if (messageCreatedAtMs <= 0L) return false
        return messageCreatedAtMs >= enabledSinceMs
    }
}
