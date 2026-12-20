package me.rerere.rikkahub.utils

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
}
