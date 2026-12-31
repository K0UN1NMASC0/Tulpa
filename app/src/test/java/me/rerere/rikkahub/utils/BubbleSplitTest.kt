package me.rerere.rikkahub.utils

import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.data.datastore.normalizedReplyBubbleSpacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleSplitTest {

    @Test
    fun `splits on natural line breaks`() {
        val result = BubbleSplit.splitWithTranslation("晚上好\n今天回来得好晚\n想你了", null)
        assertEquals(listOf("晚上好", "今天回来得好晚", "想你了"), result.map { it.original })
        assertTrue(result.all { it.translation == null })
    }

    @Test
    fun `text without newline stays one long message`() {
        val text = "整条回复没有任何换行"
        val result = BubbleSplit.splitWithTranslation(text, null)
        assertEquals(listOf(text), result.map { it.original })
    }

    @Test
    fun `blank segments are dropped`() {
        val result = BubbleSplit.splitWithTranslation("a\n\n\nb\n", null)
        assertEquals(listOf("a", "b"), result.map { it.original })
    }

    @Test
    fun `inline Japanese line pairs with the immediately following Chinese translation`() {
        val text = listOf(
            "へえ、本当に買えたんだ！",
            "「诶，真的买到了啊！」",
            "",
            "他凑近屏幕，看着键盘前的小瓶子。",
            "",
            "でも、これでいいの？",
            "「不过，这样可以吗？」",
        ).joinToString("\n")

        val result = BubbleSplit.splitWithTranslation(text, null)

        assertEquals(3, result.size)
        assertEquals(BubbleSplit.Segment("へえ、本当に買えたんだ！", "「诶，真的买到了啊！」"), result[0])
        assertEquals(BubbleSplit.Segment("他凑近屏幕，看着键盘前的小瓶子。"), result[1])
        assertEquals(BubbleSplit.Segment("でも、これでいいの？", "「不过，这样可以吗？」"), result[2])
    }

    @Test
    fun `repeated short Japanese line still pairs with its repeated translation`() {
        val original = "大好き。".repeat(36).trimEnd()
        val translation = "「最喜欢你了。」".repeat(24).trimEnd()
        val result = BubbleSplit.splitWithTranslation("$original\n$translation", null)

        assertEquals(listOf(BubbleSplit.Segment(original, translation)), result)
    }

    @Test
    fun `translation that quotes a Japanese word is still paired as Chinese`() {
        val text = "お兄ちゃん\n「……等一下，刚才那声『兄さん』是什么意思？」\n\n他愣了一下。"

        val result = BubbleSplit.splitWithTranslation(text, null)

        assertEquals(
            listOf(
                BubbleSplit.Segment("お兄ちゃん", "「……等一下，刚才那声『兄さん』是什么意思？」"),
                BubbleSplit.Segment("他愣了一下。"),
            ),
            result,
        )
    }

    @Test
    fun `inline translation across a blank line is not paired`() {
        val text = "おはよう\n\n他朝我笑了笑。"
        val result = BubbleSplit.splitWithTranslation(text, null)

        assertEquals(
            listOf(
                BubbleSplit.Segment("おはよう"),
                BubbleSplit.Segment("他朝我笑了笑。"),
            ),
            result,
        )
    }

    @Test
    fun `sticker after inline translation stays its own segment`() {
        val text = "おはよう\n「早上好」\n\n【表情包:スキ】"
        val result = BubbleSplit.splitWithTranslation(text, null)

        assertEquals(
            listOf(
                BubbleSplit.Segment("おはよう", "「早上好」"),
                BubbleSplit.Segment("【表情包:スキ】"),
            ),
            result,
        )
    }

    @Test
    fun `multi paragraph japanese followed by a bracketed translation block pairs line by line`() {
        val first = "せっかく主導権を譲ってあげたのに、結局こっちに全部丸投げする気満々じゃん。"
        val second = "……いいよ、そんなに俺の上で平らになって甘えたいなら、起き上がる気力までまとめて俺が預かってあげる。"
        val text = listOf(
            first,
            "",
            second,
            "「好不容易才把主动权让给你，结果你分明打定主意全甩回给我嘛。",
            "……行啊，既然这么想赖在我身上撒娇，连爬起来的力气也一块儿交给我保管好了。」",
        ).joinToString("\n")

        val result = BubbleSplit.splitWithTranslation(text, null)

        assertEquals(
            listOf(
                BubbleSplit.Segment(first, "「好不容易才把主动权让给你，结果你分明打定主意全甩回给我嘛。"),
                BubbleSplit.Segment(second, "……行啊，既然这么想赖在我身上撒娇，连爬起来的力气也一块儿交给我保管好了。」"),
            ),
            result,
        )
    }

    @Test
    fun `single japanese line keeps a bracketed multi line translation together`() {
        val result = BubbleSplit.splitWithTranslation("おはよう\n「早上好，\n今天也很晴朗。」", null)

        assertEquals(
            listOf(BubbleSplit.Segment("おはよう", "「早上好，\n今天也很晴朗。」")),
            result,
        )
    }

    @Test
    fun `japanese paragraphs sharing one bracketed translation stay in one bubble`() {
        val result = BubbleSplit.splitWithTranslation("おはよう\nげんき？\n「早上好，还好吗？」", null)

        assertEquals(
            listOf(BubbleSplit.Segment("おはよう\nげんき？", "「早上好，还好吗？」")),
            result,
        )
    }

    @Test
    fun `separate bracketed translations pair with each japanese paragraph`() {
        val result = BubbleSplit.splitWithTranslation(
            "おはよう\nげんき？\n「早上好」\n「还好吗？」",
            null,
        )

        assertEquals(
            listOf(
                BubbleSplit.Segment("おはよう", "「早上好」"),
                BubbleSplit.Segment("げんき？", "「还好吗？」"),
            ),
            result,
        )
    }

    @Test
    fun `narration after a closed translation block stays its own segment`() {
        val text = "おはよう\nげんき？\n「早上好，\n还好吗？」\n他晃了晃手里的杯子。"
        val result = BubbleSplit.splitWithTranslation(text, null)

        assertEquals(
            listOf(
                BubbleSplit.Segment("おはよう", "「早上好，"),
                BubbleSplit.Segment("げんき？", "还好吗？」"),
                BubbleSplit.Segment("他晃了晃手里的杯子。"),
            ),
            result,
        )
    }

    @Test
    fun `protected markdown list is not treated as inline translation`() {
        val text = "- おはよう\n- 早上好"
        val result = BubbleSplit.splitWithTranslation(text, null)

        assertEquals(listOf(BubbleSplit.Segment(text)), result)
    }

    @Test
    fun `legacy separator is treated as a line break`() {
        val result = BubbleSplit.splitWithTranslation("晚安【分】想你", null)
        assertEquals(listOf("晚安", "想你"), result.map { it.original })
    }

    @Test
    fun `each bubble gets its own translation when line counts match`() {
        val result = BubbleSplit.splitWithTranslation(
            original = "おはよう\n会いに来てくれたの\nうれしい",
            translation = "早上好\n来看我了呀\n好开心",
        )
        assertEquals(3, result.size)
        assertEquals("おはよう", result[0].original)
        assertEquals("早上好", result[0].translation)
        assertEquals("うれしい", result[2].original)
        assertEquals("好开心", result[2].translation)
    }

    @Test
    fun `single bubble keeps its translation attached`() {
        val result = BubbleSplit.splitWithTranslation("ただいま", "我回来了")
        assertEquals(listOf(BubbleSplit.Segment("ただいま", "我回来了")), result)
    }

    @Test
    fun `uneven translation stays whole instead of being duplicated`() {
        val original = "おはよう\n今日は何するの\n楽しみだね"
        val translation = "早上好。今天要做什么呢，真期待呀。"
        val result = BubbleSplit.splitWithTranslation(original, translation)
        assertEquals(1, result.size)
        assertEquals(original, result.single().original)
        assertEquals(translation, result.single().translation)
    }

    @Test
    fun `translation with different line count is not mispaired`() {
        val original = "おはよう\n元気？"
        val translation = "早上好\n还好吗\n我很好"
        val result = BubbleSplit.splitWithTranslation(original, translation)
        assertEquals(1, result.size)
        assertEquals(translation, result.single().translation)
    }

    @Test
    fun `blank translation is ignored`() {
        val result = BubbleSplit.splitWithTranslation("a\nb", "  \n ")
        assertEquals(listOf("a", "b"), result.map { it.original })
        assertNull(result.first().translation)
    }

    @Test
    fun `fenced code block is never split`() {
        val text = "看这个\n```\nval a = 1\nval b = 2\n```\n就这样"
        val result = BubbleSplit.splitLines(text)
        assertEquals(3, result.size)
        assertTrue(result[1].contains("val b = 2"))
    }

    @Test
    fun `unclosed fenced code block stays protected while streaming`() {
        val result = BubbleSplit.splitLines("看这个\n```\nval a = 1\nval b =")
        assertEquals(listOf("看这个", "```\nval a = 1\nval b ="), result)
    }

    @Test
    fun `markdown table is never split`() {
        val text = "表格：\n| a | b |\n| - | - |\n| 1 | 2 |\n结束了"
        val result = BubbleSplit.splitLines(text)
        assertEquals(3, result.size)
        assertTrue(result[1].contains("| 1 | 2 |"))
    }

    @Test
    fun `list block is never split`() {
        val text = "清单：\n- 一\n- 二\n- 三\n说完了"
        val result = BubbleSplit.splitLines(text)
        assertEquals(3, result.size)
        assertTrue(result[1].contains("- 三"))
    }

    @Test
    fun `only messages created after enabling are eligible`() {
        val since = 1_000L
        assertFalse(BubbleSplit.isEligible(999L, since))
        assertTrue(BubbleSplit.isEligible(1_000L, since))
        assertTrue(BubbleSplit.isEligible(2_000L, since))
    }

    @Test
    fun `never enabled means nothing is eligible`() {
        assertFalse(BubbleSplit.isEligible(2_000L, 0L))
    }

    @Test
    fun `unknown message timestamp is not eligible`() {
        assertFalse(BubbleSplit.isEligible(0L, 1_000L))
    }

    @Test
    fun `bubble spacing defaults to the previous four dp gap`() {
        assertEquals(4, DisplaySetting().normalizedReplyBubbleSpacing())
    }

    @Test
    fun `bubble spacing is clamped to the supported adjustment range`() {
        assertEquals(0, DisplaySetting(replyBubbleSpacing = -3).normalizedReplyBubbleSpacing())
        assertEquals(4, DisplaySetting(replyBubbleSpacing = 4).normalizedReplyBubbleSpacing())
        assertEquals(24, DisplaySetting(replyBubbleSpacing = 99).normalizedReplyBubbleSpacing())
    }

    @Test
    fun `untranslated chinese narration is marked as narration`() {
        val result = BubbleSplit.splitWithTranslation("おはよう\n「早上好」\n\n他朝我笑了笑。", null)

        assertEquals(2, result.size)
        assertFalse(BubbleSplit.isNarrationSegment(result[0]))
        assertTrue(BubbleSplit.isNarrationSegment(result[1]))
    }

    @Test
    fun `quoted chinese dialogue and translated dialogue are not narration`() {
        val quoted = BubbleSplit.Segment(original = "「今天也一起回家吧。」")
        val translated = BubbleSplit.Segment(original = "一緒に帰ろう", translation = "「一起回家吧」")
        val chineseWithTranslation = BubbleSplit.Segment(original = "他朝我笑了笑。", translation = "他朝我笑了笑。")
        val japanese = BubbleSplit.Segment(original = "一緒に帰ろう")

        assertFalse(BubbleSplit.isNarrationSegment(quoted))
        assertFalse(BubbleSplit.isNarrationSegment(translated))
        assertFalse(BubbleSplit.isNarrationSegment(chineseWithTranslation))
        assertFalse(BubbleSplit.isNarrationSegment(japanese))
        assertFalse(BubbleSplit.isNarrationSegment(BubbleSplit.Segment(original = "……")))
    }
}
