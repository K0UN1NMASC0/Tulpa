package me.rerere.rikkahub.data.service

import me.rerere.rikkahub.data.ai.transformers.StickerListTransformer
import me.rerere.rikkahub.data.model.QuickMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactiveMessageLogicTest {

    @Test
    fun buildMessagesEndsWithTimeAnchorInNewUserTurn() {
        val silence = ProactiveMessageLogic.buildSilenceContext(now = 1_700_000_000_000L, idleMinutes = 42)
        val messages = ProactiveMessageLogic.buildMessages(
            systemPrompt = "人设",
            history = listOf(
                ProactiveHistoryItem("user", "你好"),
                ProactiveHistoryItem("assistant", "嗨"),
            ),
            silenceContext = silence,
        )
        // 最后一条是一个新轮（user），让网关不会把末尾 system 并掉、只剩 assistant 续写。
        assertEquals("user", messages.last().role)
        assertEquals(silence, messages.last().content)
        // 这一轮只含 <time_reminder> 系统标签：没有冒充用户的字句、指令或 PASS。
        assertTrue(messages.last().content.startsWith("<time_reminder>"))
        assertTrue(messages.last().content.endsWith("</time_reminder>"))
        assertEquals(1, Regex("<time_reminder>").findAll(messages.last().content).count())
        assertFalse(messages.last().content.contains("请决定"))
        assertFalse(messages.last().content.contains("PASS"))
        // 历史里的真实用户消息原样保留在前面，新加的只有末尾这一条系统标签轮。
        assertEquals(listOf("你好", silence), messages.filter { it.role == "user" }.map { it.content })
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
                ProactiveRequestMessage("user", silence),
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
        // 复用 App 自己的隐藏时间锚点格式（TimeReminderTransformer）。
        assertTrue(silence.startsWith("<time_reminder>系统注入·仅AI可见·历史时间锚点 | "))
        assertTrue(silence.contains("24小时制 | 不显示在聊天气泡"))
        // 时间按本机时区格式化，测试只校验格式，不锁定时区。
        assertTrue(Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2} \(星期[一二三四五六日]\)""").containsMatchIn(silence))
        assertTrue(silence.contains("42 分钟"))
        assertTrue(silence.contains("还没有回复"))
        // 不再有「主动消息提示词」、不再要求模型决定是否发送 / 输出 [PASS]。
        assertFalse(silence.contains("[PASS]"))
        assertFalse(silence.contains("PASS"))
        assertFalse(silence.contains("请决定"))
        assertFalse(silence.contains("主动消息"))
        assertFalse(silence.contains("主动巡检"))
        assertFalse(silence.contains("新话题"))
        // 标签里只有时间事实，不加任何说话要求。
        assertFalse(silence.contains("请"))
        assertFalse(silence.contains("你要"))
        assertFalse(silence.contains("不要"))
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

    @Test
    fun shouldSkipBeforeGenerateSkipsWhileGenerating() {
        // 用户正在生成回复（发送/重生成中）→ 无论最后一条是什么都跳过，不能插嘴。
        val guard = ProactiveMessageLogic.shouldSkipBeforeGenerate(
            lastMessageIsUser = false,
            hasActiveGeneration = true,
        )
        assertTrue(guard is ProactiveMessageLogic.ProactiveGuard.Skip)
        assertEquals("generating_busy", (guard as ProactiveMessageLogic.ProactiveGuard.Skip).reason)
    }

    @Test
    fun shouldSkipBeforeCommitSkipsWhenGenerating() {
        val guard = ProactiveMessageLogic.shouldSkipBeforeCommit(
            hasActiveGeneration = true,
            conversationChanged = false,
        )
        assertTrue(guard is ProactiveMessageLogic.ProactiveGuard.Skip)
        assertEquals("generating_busy", (guard as ProactiveMessageLogic.ProactiveGuard.Skip).reason)
    }

    @Test
    fun shouldSkipBeforeCommitSkipsWhenConversationChanged() {
        val guard = ProactiveMessageLogic.shouldSkipBeforeCommit(
            hasActiveGeneration = false,
            conversationChanged = true,
        )
        assertTrue(guard is ProactiveMessageLogic.ProactiveGuard.Skip)
        assertEquals("conversation_changed", (guard as ProactiveMessageLogic.ProactiveGuard.Skip).reason)
    }

    @Test
    fun shouldSkipBeforeCommitAllowsWhenIdleAndUnchanged() {
        assertTrue(
            ProactiveMessageLogic.shouldSkipBeforeCommit(
                hasActiveGeneration = false,
                conversationChanged = false,
            ) is ProactiveMessageLogic.ProactiveGuard.Proceed
        )
    }

    @Test
    fun stickerListInjectionUsesOnlyStickerQuickMessages() {
        val stickers = listOf(
            QuickMessage(title = "贴贴", content = "【表情包:贴贴】"),
            QuickMessage(title = "摸头", content = "【表情包:摸头】"),
            QuickMessage(title = "普通快捷语", content = "早安"),
        )
        val injection = StickerListTransformer.buildStickerListInjection(stickers)
        assertFalse(injection.isNullOrBlank())
        assertTrue(injection!!.contains("<sticker_list>"))
        assertTrue(injection.contains("贴贴"))
        assertTrue(injection.contains("摸头"))
        assertTrue(injection.contains("表情包"))
        assertFalse(injection.contains("普通快捷语"))
        // 没有任何表情包时返回 null（worker 不会注入空标签）。
        assertNull(StickerListTransformer.buildStickerListInjection(emptyList()))
        assertNull(StickerListTransformer.buildStickerListInjection(listOf(QuickMessage(title = "早安", content = "早安"))))
    }

    @Test
    fun lengthBudgetTellsModelTheConfiguredMaxTokensForThisTurn() {
        val budget = ProactiveMessageLogic.buildLengthBudget(maxTokens = 3000)
        assertTrue(budget.contains("3000 tokens"))
        assertTrue(budget.contains("300–600"))
        assertTrue(budget.contains("本轮"))
        // 只是本轮篇幅额度，不是「是否发送/什么口吻」的主动消息提示词。
        assertFalse(budget.contains("PASS"))
        assertFalse(budget.contains("请决定"))
        assertFalse(budget.contains("主动消息"))
        // 额度跟随设置；极小/非法值不会写出负数或 0。
        assertTrue(ProactiveMessageLogic.buildLengthBudget(600).contains("600 tokens"))
        assertTrue(ProactiveMessageLogic.buildLengthBudget(-1).contains("1 tokens"))
    }

    @Test
    fun lengthBudgetIsNotPartOfTheTimeAnchor() {
        val silence = ProactiveMessageLogic.buildSilenceContext(now = 1_700_000_000_000L, idleMinutes = 42)
        assertFalse(silence.contains("本轮篇幅"))
        assertFalse(silence.contains("tokens"))
    }
}
