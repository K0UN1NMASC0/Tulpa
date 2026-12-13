package me.rerere.rikkahub.utils

/**
 * 多气泡分条的纯逻辑（不依赖 Compose / Android，可直接单元测试）。
 *
 * 2026-12-13：改成和 orangechat 一样的做法——**只按模型自己写的换行拆分**，
 * 客户端不做任何「按句子 / 按段落」的猜测式加工；唯一的保护是围栏代码块和
 * Markdown 表格内部的换行不当作气泡边界（这两种结构被从中间切开会彻底坏掉）。
 *
 * 同时不再往 system 里注入任何分条指令（见 BubbleSplitTransformer），
 * 所以模型写出来的排版就是它本来想写的排版。
 */
object BubbleSplit {

    /** 旧版分隔符：历史消息里可能还留着，展示时顺手清掉。 */
    const val LEGACY_SEPARATOR = "【分】"

    /**
     * 找出不该被拆开的区间：围栏代码块、Markdown 表格。
     * 返回形如 [start, endInclusive] 的下标区间。
     */
    private fun findProtectedRanges(text: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()

        // 1) 围栏代码块 ``` ... ```
        var index = 0
        while (true) {
            val start = text.indexOf("```", index)
            if (start < 0) break
            val end = text.indexOf("```", start + 3)
            val stop = if (end < 0) text.length - 1 else end + 2
            ranges.add(start..stop)
            if (end < 0) break
            index = stop + 1
        }

        // 2) Markdown 表格：连续以 | 开头的行
        val lines = text.lines()
        var offset = 0
        var tableStart = -1
        var tableEnd = -1
        for (line in lines) {
            val isTableLine = line.trimStart().startsWith("|")
            if (isTableLine) {
                if (tableStart < 0) tableStart = offset
                tableEnd = offset + line.length - 1
            } else if (tableStart >= 0) {
                ranges.add(tableStart..tableEnd)
                tableStart = -1
            }
            offset += line.length + 1
        }
        if (tableStart >= 0) ranges.add(tableStart..tableEnd)

        // 3) 列表 / 引用 / 标题等结构化行：连续出现时整块保护，
        //    否则一个列表会被拆成好几个气泡，排版就"很怪"了。
        offset = 0
        var blockStart = -1
        var blockEnd = -1
        for (line in lines) {
            val trimmed = line.trimStart()
            val isStructured = trimmed.startsWith("- ") || trimmed.startsWith("* ") ||
                trimmed.startsWith("+ ") || trimmed.startsWith("> ") ||
                trimmed.startsWith("#") || STRUCTURED_NUMBER.matches(trimmed)
            if (isStructured) {
                if (blockStart < 0) blockStart = offset
                blockEnd = offset + line.length - 1
            } else if (blockStart >= 0 && trimmed.isNotEmpty()) {
                ranges.add(blockStart..blockEnd)
                blockStart = -1
            }
            offset += line.length + 1
        }
        if (blockStart >= 0) ranges.add(blockStart..blockEnd)

        return ranges
    }

    private val STRUCTURED_NUMBER = Regex("^\\d+[.)]\\s.*")

    /**
     * 按换行把一条回复切成多条气泡。
     *
     * - 换行边界完全由模型输出的换行决定；
     * - 代码块 / 表格内部的换行不拆；
     * - 每段 trim，纯空白段丢弃；
     * - 切不出 2 段以上时原样返回一条。
     */
    fun splitLines(text: String): List<String> {
        if (text.isBlank()) return listOf(text)

        // 历史消息里的旧分隔符先当换行处理
        val normalized = text.replace(LEGACY_SEPARATOR, "\n")
        val protectedRanges = findProtectedRanges(normalized)
        fun isProtected(index: Int) = protectedRanges.any { index in it }

        val segments = mutableListOf<String>()
        val current = StringBuilder()
        for (index in normalized.indices) {
            val ch = normalized[index]
            if (ch == '\n' && !isProtected(index)) {
                segments.add(current.toString())
                current.clear()
            } else {
                current.append(ch)
            }
        }
        segments.add(current.toString())

        val result = segments
            .map { it.trim('\r').trim() }
            .filter { it.isNotBlank() }

        return if (result.size <= 1) listOf(normalized.trim()) else result
    }

    /**
     * 判断某条消息是否允许分条：
     * 只对「开关打开之后新生成」的消息分条，历史消息保持原样。
     */
    fun isEligible(messageCreatedAtMs: Long, enabledSinceMs: Long): Boolean {
        if (enabledSinceMs <= 0L) return false
        if (messageCreatedAtMs <= 0L) return false
        return messageCreatedAtMs >= enabledSinceMs
    }
}
