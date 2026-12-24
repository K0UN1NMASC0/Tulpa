package me.rerere.rikkahub.data.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactiveMessageLogicTest {

    @Test
    fun buildMessagesNeverInjectsSyntheticUserTrigger() {
        val messages = ProactiveMessageLogic.buildMessages(
            systemPrompt = "人设",
            history = listOf(
                ProactiveHistoryItem("user", "你好"),
                ProactiveHistoryItem("assistant", "嗨"),
            ),
        )
        // 最后一条是 system 触发指令，而不是伪造的 user 消息。
        assertEquals("system", messages.last().role)
        assertEquals(ProactiveMessageLogic.TRIGGER_INSTRUCTION, messages.last().content)
        // 全程不存在任何 role:user 的临时触发消息。
        assertEquals(listOf("你好"), messages.filter { it.role == "user" }.map { it.content })
    }

    @Test
    fun buildMessagesKeepsHistoryAndDropsBlanksAndNonChatRoles() {
        val messages = ProactiveMessageLogic.buildMessages(
            systemPrompt = "sys",
            history = listOf(
                ProactiveHistoryItem("user", " 你好 "),
                ProactiveHistoryItem("assistant", "   "),
                ProactiveHistoryItem("system", "不该出现"),
                ProactiveHistoryItem("assistant", "嗨"),
            ),
        )
        assertEquals(
            listOf(
                ProactiveRequestMessage("system", "sys"),
                ProactiveRequestMessage("user", "你好"),
                ProactiveRequestMessage("assistant", "嗨"),
                ProactiveRequestMessage("system", ProactiveMessageLogic.TRIGGER_INSTRUCTION),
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
    fun triggerInstructionIsSelfContainedAndInternal() {
        val t = ProactiveMessageLogic.TRIGGER_INSTRUCTION
        assertTrue(t.contains("[PASS]"))
        assertTrue(t.contains("这不是用户发来的消息"))
        assertTrue(t.contains("历史里最后一条是 user 消息"))
        assertTrue(t.contains("绝不允许重新解释、回应或续写用户最近那条消息"))
    }

    @Test
    fun shouldSkipBeforeGenerateSkipsUnansweredUser() {
        // 最后一条是用户消息（还没被回复）时，无论哪种模式都跳过。
        val idle = ProactiveMessageLogic.shouldSkipBeforeGenerate(true, "IDLE", false)
        assertTrue(idle is ProactiveMessageLogic.ProactiveGuard.Skip)
        assertEquals("waiting_assistant", (idle as ProactiveMessageLogic.ProactiveGuard.Skip).reason)
        val free = ProactiveMessageLogic.shouldSkipBeforeGenerate(true, "FREE", false)
        assertTrue(free is ProactiveMessageLogic.ProactiveGuard.Skip)
    }

    @Test
    fun shouldSkipBeforeGenerateSkipsIdleWhenSourceSettled() {
        // IDLE「接续话题」在源用户消息已被普通回复处理后必须跳过（否则复读）。
        val idleSettled = ProactiveMessageLogic.shouldSkipBeforeGenerate(false, "IDLE", true)
        assertTrue(idleSettled is ProactiveMessageLogic.ProactiveGuard.Skip)
        assertEquals("idle_source_handled", (idleSettled as ProactiveMessageLogic.ProactiveGuard.Skip).reason)
    }

    @Test
    fun shouldSkipBeforeGenerateAllowsFreeAndUnsettledIdle() {
        // FREE（自由开新话题）即使源已处理也放行，功能仍可用。
        assertTrue(ProactiveMessageLogic.shouldSkipBeforeGenerate(false, "FREE", true) is ProactiveMessageLogic.ProactiveGuard.Proceed)
        // IDLE 在源未处理（首次/主动消息之后）时放行。
        assertTrue(ProactiveMessageLogic.shouldSkipBeforeGenerate(false, "IDLE", false) is ProactiveMessageLogic.ProactiveGuard.Proceed)
    }
}
