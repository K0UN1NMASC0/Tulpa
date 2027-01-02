package me.rerere.rikkahub.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranslationLineSplitterTest {

    @Test
    fun `split alternating japanese and chinese lines`() {
        val result = TranslationLineSplitter.split(
            "こんにちは\n你好\n元気ですか？\n还好吗？"
        )
        assertEquals("こんにちは\n元気ですか？", result?.original)
        assertEquals("你好\n还好吗？", result?.translation)
    }

    @Test
    fun `chinese-only text is not split`() {
        assertNull(TranslationLineSplitter.split("你好\n世界"))
    }

    @Test
    fun `sticker-only line stays in original and does not break context`() {
        val result = TranslationLineSplitter.split(
            "こんにちは\n【表情包:打招呼】\n你好"
        )
        assertEquals("こんにちは\n【表情包:打招呼】", result?.original)
        assertEquals("你好", result?.translation)
    }

    @Test
    fun `mixed chinese and sticker line is kept in original`() {
        val result = TranslationLineSplitter.split(
            "こんにちは\n你好【表情包:笑】"
        )
        assertNull(result)
    }

    @Test
    fun `text without japanese is not split`() {
        assertNull(TranslationLineSplitter.split("English line\n中文行"))
    }
}
