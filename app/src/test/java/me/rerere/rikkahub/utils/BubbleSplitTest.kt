package me.rerere.rikkahub.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 多气泡分条纯逻辑的单元测试。
 * 覆盖：正常切分、无分隔符退化、空分隔符、空段丢弃、只对开关开启后的消息生效。
 */
class BubbleSplitTest {

    @Test
    fun `split by separator returns trimmed non-blank segments`() {
        val result = BubbleSplit.split("晚上好\n【分】\n今天回来得好晚\n【分】想你", "【分】")
        assertEquals(listOf("晚上好", "今天回来得好晚", "想你"), result)
    }

    @Test
    fun `text without separator stays one segment`() {
        val text = "整条回复没有任何分隔符"
        assertEquals(listOf(text), BubbleSplit.split(text, "【分】"))
    }

    @Test
    fun `empty separator falls back to single segment`() {
        val text = "a【分】b"
        assertEquals(listOf(text), BubbleSplit.split(text, ""))
    }

    @Test
    fun `blank segments are dropped`() {
        assertEquals(listOf("a", "b"), BubbleSplit.split("【分】a【分】【分】b【分】", "【分】"))
    }

    @Test
    fun `separator only text falls back to original`() {
        val text = "【分】【分】"
        assertEquals(listOf(text), BubbleSplit.split(text, "【分】"))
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
