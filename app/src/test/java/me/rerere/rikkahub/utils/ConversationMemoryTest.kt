package me.rerere.rikkahub.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 会话长期记忆（压缩日记）纯逻辑的单元测试。
 * 覆盖：旧记忆与新日记的合并顺序、空白过滤、覆盖锚点、注入块格式与空摘要退化。
 */
class ConversationMemoryTest {

    @Test
    fun `merge keeps previous memory first then appends new summaries`() {
        val merged = ConversationMemory.merge(
            previous = "**2026年3月1日 傍晚** 第一次一起吃饭。",
            newSummaries = listOf("**2026年3月2日 深夜** 聊到很晚。"),
        )
        assertEquals(
            "**2026年3月1日 傍晚** 第一次一起吃饭。\n\n**2026年3月2日 深夜** 聊到很晚。",
            merged,
        )
    }

    @Test
    fun `merge without previous memory just joins new summaries`() {
        val merged = ConversationMemory.merge("", listOf("a", "b"))
        assertEquals("a\n\nb", merged)
    }

    @Test
    fun `merge drops blank parts`() {
        assertEquals("a\n\nb", ConversationMemory.merge("  ", listOf("a", "", "  ", "b")))
        assertEquals("", ConversationMemory.merge("", emptyList()))
    }

    @Test
    fun `merge trims trailing whitespace of each part`() {
        assertEquals("a\n\nb", ConversationMemory.merge("a\n", listOf("b  ")))
    }

    @Test
    fun `covered at uses max timestamp and zero when unknown`() {
        assertEquals(1_800L, ConversationMemory.coveredAtOf(listOf(1_200L, 1_800L, 900L)))
        assertEquals(0L, ConversationMemory.coveredAtOf(emptyList()))
    }

    @Test
    fun `system block frames summary as own memory without tags or prohibitions`() {
        val block = ConversationMemory.buildSystemBlock("  彼此的第一句话。  ")
        assertTrue(block.startsWith("✿ 你记得的事"))
        assertTrue(block.contains("这些是你自己的记忆"))
        assertTrue(block.contains("彼此的第一句话。"))
        assertTrue(block.trimEnd().endsWith("接着此刻的对话。）"))
        assertFalse(block.contains("<conversation_memory>"))
        assertFalse(block.contains("摘要"))
        assertFalse(block.contains("不要提"))
        assertFalse(block.contains(" 彼此的第一句话。 "))
    }

    @Test
    fun `blank summary produces no block at all`() {
        assertEquals("", ConversationMemory.buildSystemBlock(""))
        assertEquals("", ConversationMemory.buildSystemBlock("   \n "))
    }
}
