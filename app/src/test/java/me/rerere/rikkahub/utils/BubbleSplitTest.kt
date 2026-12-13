package me.rerere.rikkahub.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 多气泡分条纯逻辑的单元测试。
 *
 * 2026-12-13 起分条只按模型自然输出的换行切：
 * 代码块、表格、列表内部不切；旧分隔符【分】当换行处理。
 */
class BubbleSplitTest {

    @Test
    fun `splits on natural line breaks`() {
        val result = BubbleSplit.splitLines("晚上好\n今天回来得好晚\n想你了")
        assertEquals(listOf("晚上好", "今天回来得好晚", "想你了"), result)
    }

    @Test
    fun `text without newline stays one segment`() {
        val text = "整条回复没有任何换行"
        assertEquals(listOf(text), BubbleSplit.splitLines(text))
    }

    @Test
    fun `blank segments are dropped`() {
        assertEquals(listOf("a", "b"), BubbleSplit.splitLines("a\n\n\nb\n"))
    }

    @Test
    fun `legacy separator is treated as a line break`() {
        assertEquals(listOf("晚安", "想你"), BubbleSplit.splitLines("晚安【分】想你"))
    }

    @Test
    fun `fenced code block is never split`() {
        val text = "看这个\n```\nval a = 1\nval b = 2\n```\n就这样"
        val result = BubbleSplit.splitLines(text)
        assertEquals(3, result.size)
        assertTrue(result[1].contains("val b = 2"))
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
