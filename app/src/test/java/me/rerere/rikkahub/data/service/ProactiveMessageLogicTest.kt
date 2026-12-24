package me.rerere.rikkahub.data.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactiveMessageLogicTest {

    @Test
    fun buildMessagesNeverInjectsSyntheticUserTrigger() {
        val silence = ProactiveMessageLogic.buildSilenceContext(now = 1_700_000_000_000L, idleMinutes = 42)
        val messages = ProactiveMessageLogic.buildMessages(
            systemPrompt = "人设",
            history = listOf(
                ProactiveHistoryItem("user", "你好"),
                ProactiveHistoryItem("assistant", "嗨"),
            ),
            silenceContext = silence,
        )
        // 最后一条是只陈述时间与沉默事实的 system 上下文，而不是伪造的 user 消息。
        assertEquals("system", messages.last().role)
        assertEquals(silence, messages.last().content)
        // 全程不存在任何 role:user 的临时触发消息。
        assertEquals(listOf("你好"), messages.filter { it.role == "user" }.map { it.content })
    }

    @Test
    fun buildMessagesKeepsHistoryAndDropsBlanksAndNonChatRoles() {
        val silence = "<time_reminder>test</time_reminder>"
        val messages = ProactiveMessageLogic.buildMessages(
            systemPrompt = "sys",
            history = listOf(
                ProactiveHistoryItem("user", " 你好 "),
                ProactiveHistoryItem("assistant", "   "),
                ProactiveHistoryItem("system", "不该出现"),
                ProactiveHistoryItem("assistant", "嗨"),
            ),
            silenceContext = silence,
        )
        assertEquals(
            listOf(
                ProactiveRequestMessage("system", "sys"),
                ProactiveRequestMessage("user", "你好"),
                ProactiveRequestMessage("assistant", "嗨"),
                ProactiveRequestMessage("system", silence),
            ),
            messages,
        )
    }

    @Test
    fun isPassDetectsAllSkipForms() {
        assertTrue(ProactiveMessageLogic.isPass(null))
        assertTrue(ProactiveMessageLogic.isPass(""))
        assertTrue(ProactiveMessageLogic.isPass("   "))
        assertTrue(ProactiveMessageLogic.isPass("[PASS]"))
        assertTrue(ProactiveMessageLogic.isPass("[pass]"))
        assertTrue(ProactiveMessageLogic.isPass("PASS"))
        assertTrue(ProactiveMessageLogic.isPass("pass"))
        assertTrue(ProactiveMessageLogic.isPass("（PASS）"))
        assertTrue(ProactiveMessageLogic.isPass("PASS。"))
        assertTrue(ProactiveMessageLogic.isPass("<think>想想</think>[PASS]"))
        assertTrue(ProactiveMessageLogic.isPass("[PASS] 今天先不发了"))
    }

    @Test
    fun isPassDoesNotSwallowRealContent() {
        assertFalse(ProactiveMessageLogic.isPass("我想你了，今天过得好吗？"))
        assertFalse(ProactiveMessageLogic.isPass("今天想聊传球，一起 pass 一下这个球"))
        assertFalse(ProactiveMessageLogic.isPass("Pass the ball to me"))
        assertFalse(ProactiveMessageLogic.isPass("「PASS」是你上次说的暗号吗"))
    }

    @Test
    fun silenceContextOnlyStatesFactsWithoutInstructionsOrPass() {
        val silence = ProactiveMessageLogic.buildSilenceContext(now = 1_700_000_000_000L, idleMinutes = 42)
        assertTrue(silence.contains("现在时间："))
        assertTrue(silence.contains("42 分钟"))
        assertTrue(silence.contains("还没有回复"))
        // 不再有「主动消息提示词」、不再要求模型决定是否发送 / 输出 [PASS]。
        assertFalse(silence.contains("[PASS]"))
        assertFalse(silence.contains("PASS"))
        assertFalse(silence.contains("请决定"))
        assertFalse(silence.contains("主动消息"))
        assertFalse(silence.contains("主动巡检"))
        assertFalse(silence.contains("新话题"))
    }

    @Test
    fun silenceContextHandlesJustSentMessage() {
        val silence = ProactiveMessageLogic.buildSilenceContext(now = 1_700_000_000_000L, idleMinutes = 0)
        assertTrue(silence.contains("不到 1 分钟"))
        assertFalse(silence.contains("0 分钟"))
    }

    @Test
    fun shouldSkipBeforeGenerateSkipsUnansweredUser() {
        // 最后一条是用户消息（还没被回复）时跳过，等普通回复先完成。
        val guard = ProactiveMessageLogic.shouldSkipBeforeGenerate(true)
        assertTrue(guard is ProactiveMessageLogic.ProactiveGuard.Skip)
        assertEquals("waiting_assistant", (guard as ProactiveMessageLogic.ProactiveGuard.Skip).reason)
    }

    @Test
    fun shouldSkipBeforeGenerateAllowsAfterNormalReply() {
        // 普通回复已完成后（最后一条是助手自己的回复）→ 放行，让引擎在沉默后自然追问。
        assertTrue(
            ProactiveMessageLogic.shouldSkipBeforeGenerate(false) is ProactiveMessageLogic.ProactiveGuard.Proceed
        )
    }
}
