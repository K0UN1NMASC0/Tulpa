package me.rerere.rikkahub.data.model

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.rerere.ai.ui.UIMessage
import kotlin.math.abs
import kotlin.uuid.Uuid

data class RecoveredFavoriteMessage(
    val nodeId: Uuid,
    val message: UIMessage,
)

/**
 * 旧版收藏只保存了 160 字的 previewText；这里只从原对话里找回收藏的那一条消息，
 * 不会返回相邻消息，也不会用于渲染整个窗口。
 */
object FavoriteLegacyRecovery {
    private val timeReminderPattern = Regex("""<time_reminder>[\s\S]*?</time_reminder>\n?""")
    private val whitespacePattern = Regex("""[\s\u00A0\u3000]+""")
    private val invisiblePattern = Regex("""[\u200B-\u200D\uFEFF]""")
    private val placeholderPreviews = setOf(
        "[User Message]",
        "[Assistant Message]",
        "[System Message]",
        "[Tool Message]",
    )
    private const val TIME_TOLERANCE_MILLIS = 5 * 60 * 1000L

    fun findMessage(
        conversation: Conversation,
        favoriteNodeId: Uuid,
        favoriteMessageId: String?,
        preview: String,
        favoriteCreatedAtMillis: Long,
    ): RecoveredFavoriteMessage? {
        val candidates = conversation.messageNodes.flatMap { node ->
            node.messages.map { message -> RecoveredFavoriteMessage(node.id, message) }
        }
        if (!favoriteMessageId.isNullOrBlank()) {
            candidates.firstOrNull { it.message.id.toString() == favoriteMessageId }?.let { return it }
        }

        val needles = previewNeedles(preview)
        if (needles.isEmpty()) {
            val node = conversation.messageNodes.firstOrNull { it.id == favoriteNodeId }
                ?: return null
            return runCatching { RecoveredFavoriteMessage(node.id, node.currentMessage) }.getOrNull()
        }

        conversation.messageNodes.firstOrNull { it.id == favoriteNodeId }?.let { node ->
            node.messages.firstOrNull { messageMatches(it, needles) }?.let { message ->
                return RecoveredFavoriteMessage(node.id, message)
            }
        }

        val withTimes = candidates.mapNotNull { candidate ->
            if (!messageMatches(candidate.message, needles)) return@mapNotNull null
            candidate to abs(favoriteCreatedAtMillis - candidate.message.createdAtMillis())
        }
        if (withTimes.isEmpty()) return null
        val notAfterFavorite = withTimes.filter { (candidate, distance) ->
            candidate.message.createdAtMillis() <= favoriteCreatedAtMillis + TIME_TOLERANCE_MILLIS
        }
        val pool = if (notAfterFavorite.isNotEmpty()) notAfterFavorite else withTimes
        return pool.minByOrNull { (_, distance) -> distance }?.first
    }

    private fun previewNeedles(preview: String): List<String> {
        if (preview.isBlank() || preview.trim() in placeholderPreviews) return emptyList()
        return textVariants(preview)
            .map { it.trimEnd('…', ' ', '.') }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    private fun messageMatches(message: UIMessage, needles: List<String>): Boolean {
        val variants = textVariants(message.buildFavoriteMessageSnapshot().text)
        return needles.any { needle -> variants.any { it.startsWith(needle) } }
    }

    /** 归一化文案；同时覆盖旧 previewText 的原始 Markdown 与当前 previewForStorage 的纯文本。 */
    private fun textVariants(raw: String): List<String> {
        val normalized = raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .let { timeReminderPattern.replace(it, "") }
            .let { invisiblePattern.replace(it, "") }
        val rawVariant = normalizeWhitespace(normalized)
        val plainVariant = normalizeWhitespace(FavoriteContentFormatter.markdownToPlainText(normalized))
        return listOf(rawVariant, plainVariant).filter { it.isNotEmpty() }.distinct()
    }

    private fun normalizeWhitespace(text: String): String {
        return text
            .replace(whitespacePattern, " ")
            .trim()
            .dropWhile { !it.isLetterOrDigit() }
            .trim()
    }

    private fun UIMessage.createdAtMillis(): Long {
        return createdAt.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    }
}
