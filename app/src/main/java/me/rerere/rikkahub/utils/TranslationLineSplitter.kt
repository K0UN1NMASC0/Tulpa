package me.rerere.rikkahub.utils

/**
 * 把「日文原文行 + 中文译文行」的混合文本拆成 (原文, 译文)。
 *
 * 支持交替排版，例如：
 *
 *   こんにちは
 *   你好
 *   元気？
 *   还好吗？
 *
 * 会得到原文「こんにちは\n元気？」和译文「你好\n还好吗？」，而不是只抓尾部最后一段中文。
 * 纯表情包行视为中性行，不参与日/中判断。
 */
object TranslationLineSplitter {
    private val KANA_REGEX = Regex("""[\u3040-\u30ff]""")
    private val CHINESE_CHAR_REGEX = Regex("""[\u4e00-\u9fff]""")

    data class Result(
        val original: String,
        val translation: String,
    )

    private enum class LineKind { Neutral, Japanese, Chinese, Other }

    fun split(text: String): Result? {
        if (text.isBlank()) return null
        val lines = text.split("\n")
        val kinds = lines.map { raw ->
            val content = StickerTags.stripAll(raw)
            if (!StickerTags.hasSticker(raw)) {
                when {
                    content.isEmpty() -> LineKind.Neutral
                    KANA_REGEX.containsMatchIn(content) -> LineKind.Japanese
                    CHINESE_CHAR_REGEX.containsMatchIn(content) -> LineKind.Chinese
                    else -> LineKind.Other
                }
            } else {
                // 带表情包的行保留在原文里，不挪进译文；但纯表情包行也不打断上下文判断。
                when {
                    content.isEmpty() -> LineKind.Neutral
                    KANA_REGEX.containsMatchIn(content) -> LineKind.Japanese
                    CHINESE_CHAR_REGEX.containsMatchIn(content) -> LineKind.Other
                    else -> LineKind.Other
                }
            }
        }

        val extracted = BooleanArray(lines.size)
        var lastSignificant = LineKind.Neutral
        var inTranslationBlock = false
        lines.indices.forEach { index ->
            when (kinds[index]) {
                LineKind.Neutral -> Unit
                LineKind.Japanese -> {
                    lastSignificant = LineKind.Japanese
                    inTranslationBlock = false
                }

                LineKind.Chinese -> {
                    if (inTranslationBlock || lastSignificant == LineKind.Japanese) {
                        extracted[index] = true
                        inTranslationBlock = true
                        lastSignificant = LineKind.Chinese
                    } else {
                        lastSignificant = LineKind.Other
                    }
                }

                LineKind.Other -> {
                    lastSignificant = LineKind.Other
                    inTranslationBlock = false
                }
            }
        }
        if (extracted.none { it }) return null

        val original = lines.indices
            .filter { !extracted[it] }
            .map { lines[it].trimEnd() }
            .joinToString("\n")
            .trim()
        val translation = lines.indices
            .filter { extracted[it] }
            .map { lines[it].trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        if (original.isBlank() || translation.isBlank()) return null
        return Result(original = original, translation = translation)
    }
}
