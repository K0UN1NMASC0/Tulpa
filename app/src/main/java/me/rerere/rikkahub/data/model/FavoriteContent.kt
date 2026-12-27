package me.rerere.rikkahub.data.model

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

enum class FavoriteCategory(val label: String) {
    LONG_FORM("长文番外"),
    DAILY("日常对话"),
}

data class FavoriteDisplayContent(
    val title: String?,
    val excerpt: String,
    val body: String,
    val plainText: String,
    val category: FavoriteCategory,
)

/** 对话收藏的纯文本整理逻辑：不依赖 Android，方便单测。 */
object FavoriteContentFormatter {
    const val LONG_FORM_MIN_CHARS = 260
    const val EXCERPT_MAX_CHARS = 360

    private val timeReminderPattern = Regex("""<time_reminder>[\s\S]*?</time_reminder>\n?""")
    private val titlePattern = Regex("""《([^》\n]+)》|【([^】\n]+)】""")
    private val stickerPattern = Regex("""[【\[]\s*表情包\s*(?:[:：][^】\]]*)?[】\]]|\[\[\s*SEND_EMOJI[^\]]*\]\]""")
    private val imagePattern = Regex("""!\[([^\]]*)]\([^)]*\)""")
    private val linkPattern = Regex("""\[([^\]]+)]\([^)]*\)""")
    private val strikePattern = Regex("""~~(.+?)~~""")
    private val italicPattern = Regex("""(?<!\*)\*([^*\n]+)\*(?!\*)""")
    private val escapePattern = Regex("""\\([\\`*_{}\[\]()#+\-.!>])""")
    private val headingPattern = Regex("""^#{1,6}\s+""")
    private val bulletPattern = Regex("""^[-*+]\s+""")
    private val orderedPattern = Regex("""^(\d+)[.)]\s+""")
    private val taskPattern = Regex("""^\[[ xX]]\s+""")
    private val rulePattern = Regex("""^\s*([-*_]\s*){3,}$""")
    private val tableDividerPattern = Regex("""^\s*\|?(\s*:?-+:?\s*\|)+\s*:?-+:?\s*\|?\s*$""")
    private val htmlBreakPattern = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)

    fun display(markdown: String): FavoriteDisplayContent {
        val cleaned = timeReminderPattern.replace(markdown.replace("\r\n", "\n").replace('\r', '\n'), "")
        val titleMatch = titlePattern.findAll(cleaned).firstOrNull { titleOf(it) != null }
        val title = titleMatch?.let(::titleOf)
        val body = if (titleMatch != null && title != null) {
            removeTitle(cleaned, titleMatch, title)
        } else {
            cleaned
        }
        val plainText = markdownToPlainText(cleaned)
        val excerpt = clip(markdownToPlainText(body).trim(), EXCERPT_MAX_CHARS)
        val category = if (title != null || plainText.length >= LONG_FORM_MIN_CHARS) {
            FavoriteCategory.LONG_FORM
        } else {
            FavoriteCategory.DAILY
        }
        return FavoriteDisplayContent(
            title = title,
            excerpt = excerpt,
            body = body.trim(),
            plainText = plainText,
            category = category,
        )
    }

    fun previewForStorage(text: String, maxLength: Int = 160): String {
        return clip(markdownToPlainText(text).trim(), maxLength)
    }

    fun formatDate(epochMillis: Long): String {
        val date = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        val month = date.monthValue.toString().padStart(2, '0')
        val day = date.dayOfMonth.toString().padStart(2, '0')
        return "${date.year}.$month.$day"
    }

    /** 完整对话里每条消息旁的小时间，例如 12.25 · 14:09。解析失败就不显示。 */
    fun formatMessageTime(createdAt: String): String {
        val time = runCatching { LocalDateTime.parse(createdAt) }.getOrNull() ?: return ""
        val month = time.monthValue.toString().padStart(2, '0')
        val day = time.dayOfMonth.toString().padStart(2, '0')
        val hour = time.hour.toString().padStart(2, '0')
        val minute = time.minute.toString().padStart(2, '0')
        return "$month.$day · $hour:$minute"
    }

    fun markdownToPlainText(markdown: String): String {
        if (markdown.isBlank()) return ""
        val normalized = timeReminderPattern.replace(
            markdown.replace("\r\n", "\n").replace('\r', '\n'),
            "",
        )
        val result = mutableListOf<String>()
        var inFence = false
        for (raw in normalized.lines()) {
            val trimmed = raw.trim()
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                inFence = !inFence
                continue
            }
            if (trimmed.isEmpty()) continue
            if (inFence) {
                result += trimmed
                continue
            }
            val line = cleanLine(trimmed)
            if (line.isNotBlank()) result += line
        }
        return result.joinToString("\n")
    }

    private fun cleanLine(trimmed: String): String {
        if (rulePattern.matches(trimmed) || tableDividerPattern.matches(trimmed)) return ""
        var line = trimmed
        line = headingPattern.replace(line, "")
        while (line.startsWith(">")) {
            line = line.removePrefix(">").trimStart()
        }
        line = taskPattern.replace(line, "")
        line = bulletPattern.replace(line, "· ")
        line = orderedPattern.replace(line) { "${it.groupValues[1]}. " }
        if (line.startsWith("|") && line.endsWith("|") && line.count { it == '|' } >= 2) {
            line = line.trim('|').split('|').joinToString(" · ") { it.trim() }
        }
        line = htmlBreakPattern.replace(line, "\n")
        line = imagePattern.replace(line) { it.groupValues[1].ifBlank { "〔图片〕" } }
        line = linkPattern.replace(line) { it.groupValues[1] }
        line = stickerPattern.replace(line, "〔表情〕")
        line = strikePattern.replace(line) { it.groupValues[1] }
        line = line.replace("**", "").replace("__", "").replace("`", "")
        line = italicPattern.replace(line) { it.groupValues[1] }
        line = escapePattern.replace(line) { it.groupValues[1] }
        return line.trim()
    }

    private fun titleOf(match: MatchResult): String? {
        val inner = match.groupValues[1].ifBlank { match.groupValues[2] }.trim()
        if (inner.isBlank()) return null
        if (inner.replace(Regex("""\s+"""), "").startsWith("表情包")) return null
        val plain = markdownToPlainText(inner).replace("\n", " ").trim()
        return plain.ifBlank { null }
    }

    private fun removeTitle(text: String, match: MatchResult, title: String): String {
        val lineStart = text.lastIndexOf('\n', (match.range.first - 1).coerceAtLeast(0)).let {
            if (it < 0) 0 else it + 1
        }
        val nextBreak = text.indexOf('\n', match.range.last + 1)
        val lineEnd = if (nextBreak < 0) text.length else nextBreak
        val line = text.substring(lineStart, lineEnd)
        val plainLine = markdownToPlainText(line).trim().trimEnd('：', ':', '。', '·', '—', '-')
        val rawTitle = match.value.trim()
        val onlyTitleOnLine = plainLine == rawTitle ||
            plainLine == title ||
            plainLine == "《$title》" ||
            plainLine == "【$title】"
        if (onlyTitleOnLine) {
            val removeEnd = if (nextBreak < 0) lineEnd else (lineEnd + 1).coerceAtMost(text.length)
            return text.removeRange(lineStart, removeEnd)
        }
        return text.removeRange(match.range)
            .replace(Regex("""\*\*\s*\*\*|__\s*__"""), "")
    }

    private fun clip(text: String, maxLength: Int): String {
        if (text.length <= maxLength) return text
        var end = maxLength.coerceAtLeast(0)
        if (end > 0 && Character.isHighSurrogate(text[end - 1])) end -= 1
        return text.substring(0, end).trimEnd() + "…"
    }
}
