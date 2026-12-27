package me.rerere.rikkahub.data.model

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class FavoriteContentFormatterTest {

    @Test
    fun extractsTitleAndRemovesItFromExcerpt() {
        val markdown = """
            **【雪夜の約束】**

            ― 窓の外は、しんしんと雪が降っていた。
            **「ずっと、そばにいてくれる？」**

            > 译文：要是能一直陪在我身边就好了。
        """.trimIndent()

        val display = FavoriteContentFormatter.display(markdown)

        assertEquals("雪夜の約束", display.title)
        assertEquals(FavoriteCategory.LONG_FORM, display.category)
        assertFalse(display.excerpt.contains("雪夜の約束"))
        assertFalse(display.excerpt.contains("**"))
        assertTrue(display.excerpt.contains("しんしんと雪"))
        assertTrue(display.excerpt.contains("ずっと、そばにいてくれる"))
        assertTrue(display.excerpt.contains("要是能一直陪在我身边就好了"))
        assertTrue(display.body.contains("**「ずっと"))
    }

    @Test
    fun doesNotTreatStickerBracketAsTitle() {
        val text = "【表情包：猫猫震惊】\n今天也辛苦啦，早点休息。"

        val display = FavoriteContentFormatter.display(text)

        assertNull(display.title)
        assertEquals(FavoriteCategory.DAILY, display.category)
        assertFalse(display.excerpt.contains("表情包"))
        assertTrue(display.excerpt.contains("〔表情〕"))
        assertTrue(display.excerpt.contains("今天也辛苦啦"))
    }

    @Test
    fun dailyDialogueStaysPlainAndKeepsTranslationText() {
        val text = "こんばんは。今日はどうしてた？\n\n「おかえりなさい」\n\n晚安，今天过得怎么样？"

        val display = FavoriteContentFormatter.display(text)

        assertNull(display.title)
        assertEquals(FavoriteCategory.DAILY, display.category)
        assertEquals("こんばんは。今日はどうしてた？\n「おかえりなさい」\n晚安，今天过得怎么样？", display.excerpt)
    }

    @Test
    fun extractsBookTitleWhenItAppearsInline() {
        val markdown = "今天读到一句《月亮与六便士》里的话。\n\n**满地都是六便士，他却抬头看见了月亮。**"

        val display = FavoriteContentFormatter.display(markdown)

        assertEquals("月亮与六便士", display.title)
        assertFalse(display.excerpt.contains("月亮与六便士"))
        assertFalse(display.excerpt.contains("**"))
        assertTrue(display.excerpt.contains("满地都是六便士，他却抬头看见了月亮。"))
    }

    @Test
    fun markdownToPlainTextRemovesMarkupButKeepsMeaning() {
        val markdown = """
            ## 小さな約束

            **「おかえりなさい」**

            > 欢迎回来

            ```kotlin
            println("hi")
            ```

            ---

            [链接](https://example.com) ![图](image.png)
            <time_reminder>系统注入·仅AI可见·时间锚点</time_reminder>
        """.trimIndent()

        val plain = FavoriteContentFormatter.markdownToPlainText(markdown)

        assertEquals(
            "小さな約束\n「おかえりなさい」\n欢迎回来\nprintln(\"hi\")\n链接 图",
            plain,
        )
        assertFalse(plain.contains("**"))
        assertFalse(plain.contains("time_reminder"))
        assertFalse(plain.contains("##"))
    }

    @Test
    fun previewForStorageClipsLongText() {
        val preview = FavoriteContentFormatter.previewForStorage("あ".repeat(200), maxLength = 20)

        assertEquals(21, preview.length)
        assertTrue(preview.endsWith("…"))
    }

    @Test
    fun longTextWithoutBracketsIsLongForm() {
        val display = FavoriteContentFormatter.display("あ".repeat(FavoriteContentFormatter.LONG_FORM_MIN_CHARS))

        assertNull(display.title)
        assertEquals(FavoriteCategory.LONG_FORM, display.category)
    }

    @Test
    fun snapshotKeepsFullTextTranslationAndPreviousMessage() {
        val anchor = "<time_reminder>系统注入·仅AI可见·历史时间锚点 | 2026-12-27 20:00</time_reminder>"
        val main = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(UIMessagePart.Text("こんばんは。\n$anchor\nまだ起きてる？")),
            translation = " 你好，还没睡吗？ ",
        )
        val previous = UIMessage(
            role = MessageRole.USER,
            parts = listOf(UIMessagePart.Text("今何してる？")),
        )
        val node = MessageNode.of(main)
        val previousNode = MessageNode.of(previous)

        val snapshot = NodeFavoriteTarget(
            conversationId = Uuid.random(),
            conversationTitle = "夜の窓辺 ✦ Koun",
            nodeId = node.id,
            node = node,
            previousNode = previousNode,
        ).buildFavoriteSnapshot()

        assertEquals("夜の窓辺 ✦ Koun", snapshot.conversationTitle)
        assertEquals(node.id.toString(), snapshot.nodeId)
        assertEquals("こんばんは。\nまだ起きてる？", snapshot.message.text)
        assertEquals("你好，还没睡吗？", snapshot.message.translation)
        assertEquals(main.id.toString(), snapshot.message.messageId)
        assertEquals("今何してる？", snapshot.previousMessage?.text)
        assertFalse(snapshot.message.text.contains("time_reminder"))
    }

    @Test
    fun snapshotIgnoresBrokenPreviousNodeWithoutLosingMainMessage() {
        val main = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(UIMessagePart.Text("正文还在。")),
        )
        val node = MessageNode.of(main)

        val snapshot = NodeFavoriteTarget(
            conversationId = Uuid.random(),
            conversationTitle = "窗口",
            nodeId = node.id,
            node = node,
            previousNode = MessageNode(messages = emptyList()),
        ).buildFavoriteSnapshot()

        assertEquals("正文还在。", snapshot.message.text)
        assertNull(snapshot.previousMessage)
    }

    @Test
    fun snapshotIncludesWholeConversationForOfflineReading() {
        val anchor = "<time_reminder>系统注入·仅AI可见·历史时间锚点 | 2026-12-27 20:00</time_reminder>"
        val first = UIMessage(
            role = MessageRole.USER,
            parts = listOf(UIMessagePart.Text("おかえりなさい。今日はどうだった？")),
        )
        val main = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(
                UIMessagePart.Text("【雪夜の約束】\n\n**「ずっと、そばにいてくれる？」**\n$anchor\nまだ起きてる？"),
            ),
            translation = "雪夜之约\n\n还醒着吗？",
        )
        val last = UIMessage(
            role = MessageRole.USER,
            parts = listOf(UIMessagePart.Text("うん、起きてるよ。")),
        )
        val nodes = listOf(MessageNode.of(first), MessageNode.of(main), MessageNode.of(last))

        val snapshot = NodeFavoriteTarget(
            conversationId = Uuid.random(),
            conversationTitle = "夜の窓辺",
            nodeId = nodes[1].id,
            node = nodes[1],
            previousNode = nodes[0],
            conversationNodes = nodes,
        ).buildFavoriteSnapshot()

        assertEquals(3, snapshot.conversationMessages.size)
        assertEquals(listOf("USER", "ASSISTANT", "USER"), snapshot.conversationMessages.map { it.role })
        assertEquals("おかえりなさい。今日はどうだった？", snapshot.conversationMessages[0].text)
        assertEquals("うん、起きてるよ。", snapshot.conversationMessages[2].text)
        assertTrue(snapshot.conversationMessages[1].text.contains("【雪夜の約束】"))
        assertTrue(snapshot.conversationMessages[1].text.contains("まだ起きてる？"))
        assertEquals("雪夜之约\n\n还醒着吗？", snapshot.conversationMessages[1].translation)
        assertFalse(snapshot.conversationMessages.any { it.text.contains("time_reminder") })
        assertEquals("雪夜の約束", FavoriteContentFormatter.display(snapshot.message.text).title)
    }

    @Test
    fun findsRewrittenNodeByMessageIdAfterCompression() {
        val kept = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(UIMessagePart.Text("残っているメッセージ")),
        )
        val oldNodeId = MessageNode.of(kept).id
        val renamedNodes = listOf(
            MessageNode.of(
                UIMessage(role = MessageRole.SYSTEM, parts = listOf(UIMessagePart.Text("要約"))),
            ),
            MessageNode.of(kept),
        )

        assertTrue(renamedNodes[1].id != oldNodeId)
        assertEquals(
            renamedNodes[1].id,
            findFavoriteMessageNodeId(renamedNodes, oldNodeId, kept.id.toString()),
        )
        assertNull(findFavoriteMessageNodeId(renamedNodes, oldNodeId, "no-such-message"))
    }

    @Test
    fun mergeKeepsWholeSnapshotAndAddsLiveMessagesInOrder() {
        fun snapshot(id: String, createdAt: String, text: String, translation: String? = null) =
            FavoriteMessageSnapshot(
                messageId = id,
                role = "ASSISTANT",
                text = text,
                translation = translation,
                createdAt = createdAt,
            )

        val stored = listOf(
            snapshot("m1", "2026-12-27T19:58:00", "最初の一句", "第一句译文"),
            snapshot("m2", "2026-12-27T19:59:00", "まだ起きてる？", "还醒着吗？"),
        )
        val live = listOf(
            snapshot("m2", "2026-12-27T19:59:00", "最新の文面", "最新译文"),
            snapshot("m3", "2026-12-27T20:01:00", "おやすみ"),
        )

        val merged = mergeFavoriteConversationMessages(stored, live)

        assertEquals(listOf("m1", "m2", "m3"), merged.map { it.messageId })
        assertEquals("最初の一句", merged[0].text)
        assertEquals("第一句译文", merged[0].translation)
        assertEquals("まだ起きてる？", merged[1].text)
        assertEquals("还醒着吗？", merged[1].translation)
        assertEquals("おやすみ", merged[2].text)
        assertEquals(live, mergeFavoriteConversationMessages(emptyList(), live))
        assertEquals(stored, mergeFavoriteConversationMessages(stored, emptyList()))
    }

    @Test
    fun messageTimeIsCompactAndInvalidValuesStayHidden() {
        assertEquals("12.27 · 20:05", FavoriteContentFormatter.formatMessageTime("2026-12-27T20:05:07"))
        assertEquals("", FavoriteContentFormatter.formatMessageTime(""))
        assertEquals("", FavoriteContentFormatter.formatMessageTime("not-a-time"))
    }
}
