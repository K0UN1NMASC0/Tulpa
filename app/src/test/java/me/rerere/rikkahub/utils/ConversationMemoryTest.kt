package me.rerere.rikkahub.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 会话长期记忆（压缩日记）纯逻辑的单元测试。
 * 覆盖：旧记忆与新日记何时需要重写、直接落库过滤、改写提示词、覆盖锚点与注入块格式。
 */
class ConversationMemoryTest {

    @Test
    fun `existing memory plus a new summary needs a rewrite instead of concatenation`() {
        assertTrue(
            ConversationMemory.needsRewrite(
                previous = "**2026年3月1日 傍晚** 第一次一起吃饭。",
                newSummaries = listOf("**2026年3月2日 深夜** 聊到很晚。"),
            )
        )
    }

    @Test
    fun `first compression without previous memory does not need a rewrite`() {
        assertFalse(ConversationMemory.needsRewrite("", listOf("a")))
        assertFalse(ConversationMemory.needsRewrite("", listOf("a", " ", "")))
        assertFalse(ConversationMemory.needsRewrite("old", emptyList()))
        assertFalse(ConversationMemory.needsRewrite("", emptyList()))
    }

    @Test
    fun `multiple new summaries in one batch are merged into one rewrite`() {
        assertTrue(ConversationMemory.needsRewrite("", listOf("a", "b")))
    }

    @Test
    fun `direct result takes only the single new summary or keeps old memory`() {
        assertEquals("a", ConversationMemory.directResult("  ", listOf("  a  ", "")))
        assertEquals("old", ConversationMemory.directResult(" old\n ", listOf("", " ")))
        assertEquals("", ConversationMemory.directResult("", emptyList()))
    }

    @Test
    fun `rewrite prompt asks for fade over time and contains old and new memory`() {
        val prompt = ConversationMemory.buildRewritePrompt(
            previous = "旧记忆里的一次争吵",
            newSummaries = listOf("新日记里的一起吃饭"),
            targetTokens = 800,
            additionalContext = "保留 diary 风格",
        )
        assertTrue(prompt.contains("Rewrite the existing memory and the new diary entries"))
        assertTrue(prompt.contains("Do not append the new entries after the old text"))
        assertTrue(prompt.contains("gradually fade"))
        assertTrue(prompt.contains("oldest ordinary details"))
        assertTrue(prompt.contains("around 800 tokens"))
        assertTrue(prompt.contains("旧记忆里的一次争吵"))
        assertTrue(prompt.contains("新日记里的一起吃饭"))
        assertTrue(prompt.contains("保留 diary 风格"))
    }

    @Test
    fun `rewrite prompt without previous memory merges multiple new entries`() {
        val prompt = ConversationMemory.buildRewritePrompt(
            previous = "",
            newSummaries = listOf("第一天", "第二天"),
            targetTokens = 500,
        )
        assertTrue(prompt.contains("new diary entries"))
        assertTrue(prompt.contains("There is no existing memory yet"))
        assertTrue(prompt.contains("第一天"))
        assertTrue(prompt.contains("第二天"))
        assertFalse(prompt.contains("<existing_memory>"))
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
