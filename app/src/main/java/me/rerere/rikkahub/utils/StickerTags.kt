package me.rerere.rikkahub.utils

/**
 * 表情包标签的统一解析/归一化工具。
 *
 * 历史上有三种写法：
 * - `【表情包:名字】`           用户侧/快捷消息（现在的入库统一格式）
 * - `(表情包:名字)` / `（表情包:名字）` 更早的半角/全角括号格式
 * - `[[SEND_EMOJI: 名字]]`      模型侧提示词格式（也兼容单层方括号/全角方括号）
 *
 * 渲染和存储都应通过这里归一化成 `【表情包:名字】`，这样模型、用户、表情包列表
 * 不会因为格式不同而出现「标签原样显示」或顺序错乱。
 */
data class StickerRef(
    val id: String,
    val customUrl: String? = null,
)

sealed interface StickerTextToken {
    data class Text(val text: String) : StickerTextToken
    data class Sticker(val ref: StickerRef) : StickerTextToken
}

sealed interface StickerContentBlock {
    data class Text(val text: String) : StickerContentBlock
    data class Stickers(val refs: List<StickerRef>) : StickerContentBlock
}

object StickerTags {
    private val STICKER_BRACKET_PATTERN = Regex("""【\s*表情包[:：]\s*(.+?)\s*】""")
    private val STICKER_LEGACY_PATTERN = Regex("""[(（]\s*表情包[:：]\s*(.+?)\s*[)）]""")
    private val SEND_EMOJI_PATTERN = Regex(
        """[\[［]{1,2}\s*SEND_EMOJI\s*[:：]\s*(.+?)\s*[\]］]{1,2}"""
    )
    private val INCOMPLETE_TAIL_PATTERN = Regex(
        """(?:【\s*表情包[:：]|[(（]\s*表情包[:：]|[\[［]{1,2}\s*SEND_EMOJI\s*[:：])\s*[^】)）\]］]*$"""
    )

    /** 把各种历史写法统一成 `【表情包:名字】`。 */
    fun normalize(text: String): String {
        if (text.isEmpty()) return text
        var result = SEND_EMOJI_PATTERN.replace(text) { "【表情包:${it.groupValues[1].trim()}】" }
        result = STICKER_LEGACY_PATTERN.replace(result) { "【表情包:${it.groupValues[1].trim()}】" }
        return result
    }

    private fun parseRef(raw: String): StickerRef {
        val value = raw.trim()
        val pipeIndex = value.indexOf('|')
        if (pipeIndex > 0) {
            val id = value.substring(0, pipeIndex).trim()
            val url = value.substring(pipeIndex + 1).trim()
            if (url.startsWith("http://", ignoreCase = true) ||
                url.startsWith("https://", ignoreCase = true)
            ) {
                return StickerRef(id = id, customUrl = url)
            }
        }
        return StickerRef(id = value)
    }

    /** 按出现顺序切成文本/表情包 token；空白文本段会被丢弃。 */
    fun tokens(text: String): List<StickerTextToken> {
        val normalized = normalize(text)
        if (normalized.isBlank()) return emptyList()
        val result = mutableListOf<StickerTextToken>()
        var cursor = 0
        STICKER_BRACKET_PATTERN.findAll(normalized).forEach { match ->
            if (match.range.first > cursor) {
                val segment = normalized.substring(cursor, match.range.first).trim()
                if (segment.isNotEmpty()) result.add(StickerTextToken.Text(segment))
            }
            result.add(StickerTextToken.Sticker(parseRef(match.groupValues[1])))
            cursor = match.range.last + 1
        }
        if (cursor < normalized.length) {
            val segment = normalized.substring(cursor).trim()
            if (segment.isNotEmpty()) result.add(StickerTextToken.Text(segment))
        }
        return result
    }

    /** 连续表情包合成一个气泡，文本与表情包保持原始先后顺序。 */
    fun blocks(text: String): List<StickerContentBlock> {
        val result = mutableListOf<StickerContentBlock>()
        val pendingStickers = mutableListOf<StickerRef>()
        fun flushStickers() {
            if (pendingStickers.isNotEmpty()) {
                result.add(StickerContentBlock.Stickers(pendingStickers.toList()))
                pendingStickers.clear()
            }
        }
        tokens(text).forEach { token ->
            when (token) {
                is StickerTextToken.Text -> {
                    flushStickers()
                    result.add(StickerContentBlock.Text(token.text))
                }

                is StickerTextToken.Sticker -> pendingStickers.add(token.ref)
            }
        }
        flushStickers()
        return result
    }

    fun firstRef(text: String): StickerRef? {
        val normalized = normalize(text)
        return STICKER_BRACKET_PATTERN.find(normalized)?.groupValues?.getOrNull(1)?.let(::parseRef)
    }

    fun allRefs(text: String): List<StickerRef> {
        val normalized = normalize(text)
        return STICKER_BRACKET_PATTERN.findAll(normalized)
            .map { parseRef(it.groupValues[1]) }
            .toList()
    }

    fun hasSticker(text: String): Boolean = firstRef(text) != null

    fun stripAll(text: String): String {
        return STICKER_BRACKET_PATTERN.replace(normalize(text), "").trim()
    }

    fun isPureSticker(text: String): Boolean {
        val tokenList = tokens(text)
        return tokenList.isNotEmpty() && tokenList.all { it is StickerTextToken.Sticker }
    }

    /**
     * 流式输出时标签可能还没闭合（例如 `[[SEND_EMOJI: 偷`）。
     * 只裁掉末尾未闭合的标签片段，避免半截标记闪在气泡文字里。
     */
    fun stripIncompleteTail(text: String): String {
        return INCOMPLETE_TAIL_PATTERN.replace(text, "").trimEnd()
    }
}
