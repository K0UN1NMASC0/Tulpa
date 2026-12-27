package me.rerere.rikkahub.data.model

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class FavoriteLegacyRecoveryTest {

    @Test
    fun exactMessageIdWinsEvenWhenAnotherMessageHasTheSameText() {
        val first = assistantMessage("同じ台詞。", time(19, 0))
        val target = assistantMessage("同じ台詞。", time(20, 0))
        val nodes = listOf(MessageNode.of(first), MessageNode.of(target))
        val conversation = conversation(nodes)

        val recovered = FavoriteLegacyRecovery.findMessage(
            conversation = conversation,
            favoriteNodeId = Uuid.random(),
            favoriteMessageId = target.id.toString(),
            preview = target.buildFavoritePreview(),
            favoriteCreatedAtMillis = millis(time(20, 1)),
        )

        assertEquals(target.id, recovered?.message?.id)
        assertEquals(nodes[1].id, recovered?.nodeId)
    }

    @Test
    fun oldPreviewStillMatchesAfterNodeIdWasRegeneratedByCompression() {
        val fullText = "**【雪夜の約束】**\n\n　「ずっと、そばにいてくれる？」\n\n" + "あ".repeat(220)
        val target = assistantMessage(fullText, time(20, 0))
        val node = MessageNode.of(target)
        val conversation = conversation(listOf(node))
        val oldPreview = target.buildFavoritePreview()

        val recovered = FavoriteLegacyRecovery.findMessage(
            conversation = conversation,
            favoriteNodeId = Uuid.random(),
            favoriteMessageId = null,
            preview = oldPreview,
            favoriteCreatedAtMillis = millis(time(20, 5)),
        )

        assertEquals(target.id, recovered?.message?.id)
        assertEquals(node.id, recovered?.nodeId)
    }

    @Test
    fun plainPreviewMatchesMarkdownMessageWhoseOldNodeIsGone() {
        val fullText = "**【月の窓】**\n\n" + "静かな夜の続き。".repeat(40)
        val target = assistantMessage(fullText, time(20, 0))
        val conversation = conversation(listOf(MessageNode.of(target)))
        val plainPreview = FavoriteContentFormatter.previewForStorage(fullText, maxLength = 40)

        val recovered = FavoriteLegacyRecovery.findMessage(
            conversation = conversation,
            favoriteNodeId = Uuid.random(),
            favoriteMessageId = null,
            preview = plainPreview,
            favoriteCreatedAtMillis = millis(time(20, 1)),
        )

        assertEquals(target.id, recovered?.message?.id)
    }

    @Test
    fun repeatedTextPicksTheMessageClosestToFavoriteTime() {
        val earlier = assistantMessage("また会おう。", time(12, 0))
        val later = assistantMessage("また会おう。", time(18, 0))
        val conversation = conversation(
            listOf(MessageNode.of(later), MessageNode.of(earlier))
        )

        val recovered = FavoriteLegacyRecovery.findMessage(
            conversation = conversation,
            favoriteNodeId = Uuid.random(),
            favoriteMessageId = null,
            preview = earlier.buildFavoritePreview(),
            favoriteCreatedAtMillis = millis(time(12, 1)),
        )

        assertEquals(earlier.id, recovered?.message?.id)
    }

    @Test
    fun timeReminderIsIgnoredWhenComparingFullMessageText() {
        val fullText = "**「おやすみ」**\n" +
            "<time_reminder>系统注入·仅AI可见·历史时间锚点</time_reminder>\n" +
            "まだ起きてる？"
        val target = assistantMessage(fullText, time(23, 30))
        val conversation = conversation(listOf(MessageNode.of(target)))
        val preview = target.buildFavoriteSnapshotTextForTest()

        val recovered = FavoriteLegacyRecovery.findMessage(
            conversation = conversation,
            favoriteNodeId = Uuid.random(),
            favoriteMessageId = null,
            preview = preview,
            favoriteCreatedAtMillis = millis(time(23, 31)),
        )

        assertEquals(target.id, recovered?.message?.id)
    }

    @Test
    fun returnsNullWhenTheSingleMessageIsNotInTheConversation() {
        val target = assistantMessage("別のメッセージ。", time(20, 0))
        val conversation = conversation(listOf(MessageNode.of(target)))

        val recovered = FavoriteLegacyRecovery.findMessage(
            conversation = conversation,
            favoriteNodeId = Uuid.random(),
            favoriteMessageId = "missing-message-id",
            preview = "存在しないプレビュー…",
            favoriteCreatedAtMillis = millis(time(20, 1)),
        )

        assertNull(recovered)
    }

    @Test
    fun exactNodeStillResolvesPlaceholderPreviewWhenCurrentMessageIsReadable() {
        val target = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = emptyList(),
            createdAt = time(20, 0),
        )
        val node = MessageNode.of(target)

        val recovered = FavoriteLegacyRecovery.findMessage(
            conversation = conversation(listOf(node)),
            favoriteNodeId = node.id,
            favoriteMessageId = null,
            preview = "[Assistant Message]",
            favoriteCreatedAtMillis = millis(time(20, 1)),
        )

        assertEquals(target.id, recovered?.message?.id)
        assertEquals(node.id, recovered?.nodeId)
    }

    @Test
    fun readableSnapshotRequiresActualMessageContent() {
        assertFalse(NodeFavoriteSnapshot().hasReadableContent())
        assertFalse(NodeFavoriteSnapshot(message = FavoriteMessageSnapshot(text = " ")).hasReadableContent())
        assertTrue(NodeFavoriteSnapshot(message = FavoriteMessageSnapshot(text = "全文")).hasReadableContent())
        assertTrue(
            NodeFavoriteSnapshot(message = FavoriteMessageSnapshot(translation = "译文")).hasReadableContent()
        )
        assertTrue(
            NodeFavoriteSnapshot(message = FavoriteMessageSnapshot(attachments = listOf("图片"))).hasReadableContent()
        )
    }

    private fun UIMessage.buildFavoriteSnapshotTextForTest(): String {
        return FavoriteContentFormatter.previewForStorage(
            text = buildFavoriteMessageSnapshot().text,
            maxLength = 60,
        )
    }

    private fun assistantMessage(text: String, createdAt: LocalDateTime): UIMessage {
        return UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(UIMessagePart.Text(text)),
            createdAt = createdAt,
        )
    }

    private fun conversation(nodes: List<MessageNode>): Conversation {
        return Conversation(
            assistantId = Uuid.random(),
            title = "夜の窓辺",
            messageNodes = nodes,
        )
    }

    private fun time(hour: Int, minute: Int): LocalDateTime {
        return LocalDateTime(2026, 12, 27, hour, minute, 0)
    }

    private fun millis(dateTime: LocalDateTime): Long {
        return dateTime.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    }
}
