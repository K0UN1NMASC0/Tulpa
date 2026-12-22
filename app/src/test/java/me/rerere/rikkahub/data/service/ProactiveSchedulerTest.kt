package me.rerere.rikkahub.data.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactiveSchedulerTest {
    private val minute = 60_000L
    private val baseConfig = ProactiveConfig(
        minGapMinutes = 12,
        maxGapMinutes = 80,
        periodMinutes = 180,
        maxUnanswered = 3,
        dailyLimit = 6,
    )

    private fun event(
        now: Long,
        lastActor: ProactiveActor = ProactiveActor.ASSISTANT,
        lastActivityAt: Long = now - 30 * minute,
        gaps: List<Long> = listOf(20, 20),
        lastUserMessageAt: Long = 0L,
        dayKey: String = "2026-12-18",
        revision: String = "rev-1",
    ) = ProactiveEvent(
        conversationKey = "conv-1",
        revision = revision,
        lastActivityAt = lastActivityAt,
        lastActor = lastActor,
        replyGapsMinutes = gaps,
        lastUserMessageAt = lastUserMessageAt,
        dayKey = dayKey,
    )

    @Test
    fun `idle mode waits configured period then fires`() {
        val activityAt = 1_000_000L
        val notYet = activityAt + 30 * minute
        val plan = ProactiveScheduler.plan(
            now = notYet,
            state = ProactiveState(),
            event = event(now = notYet, lastActivityAt = activityAt),
            config = baseConfig,
            seed = "assistant",
        )
        assertEquals(ProactiveMode.IDLE, plan.mode)
        assertFalse(plan.due)
        assertNotNull(plan.dueAt)
        val dueAt = plan.dueAt!!
        assertTrue(dueAt >= activityAt + 153 * minute)
        assertTrue(dueAt <= activityAt + 207 * minute)

        val duePlan = ProactiveScheduler.plan(
            now = dueAt,
            state = ProactiveState(),
            event = event(now = dueAt, lastActivityAt = activityAt),
            config = baseConfig,
            seed = "assistant",
        )
        assertTrue(duePlan.due)
        assertEquals(ProactiveMode.IDLE, duePlan.mode)
        assertEquals("idle:rev-1", duePlan.slot)
    }

    @Test
    fun `idle mode does not fire early after short answers`() {
        val activityAt = 1_000_000L
        val now = activityAt + 30 * minute
        val plan = ProactiveScheduler.plan(
            now = now,
            state = ProactiveState(),
            event = event(now = now, lastActivityAt = activityAt, gaps = listOf(2, 2)),
            config = baseConfig,
            seed = "assistant",
        )
        assertEquals(ProactiveMode.IDLE, plan.mode)
        assertFalse(plan.due)
        assertNotNull(plan.dueAt)
        assertTrue(plan.dueAt!! >= activityAt + 153 * minute)
        assertTrue(plan.dueAt!! <= activityAt + 207 * minute)
    }

    @Test
    fun `does not interrupt user's unanswered turn`() {
        val now = 5_000_000L
        val plan = ProactiveScheduler.plan(
            now = now,
            state = ProactiveState(),
            event = event(now = now, lastActor = ProactiveActor.USER),
            config = baseConfig,
            seed = "assistant",
        )
        assertFalse(plan.due)
        assertEquals("waiting_assistant", plan.reason)
    }

    @Test
    fun `backoff after unanswered proactive message`() {
        val contactAt = 1_000_000L
        val state = ProactiveState(lastContactAt = contactAt, unanswered = 1)
        val now = contactAt + 200 * minute
        val plan = ProactiveScheduler.plan(
            now = now,
            state = state,
            event = event(now = now, lastActivityAt = contactAt),
            config = baseConfig,
            seed = "assistant",
        )
        assertFalse(plan.due)
        assertEquals("backoff", plan.reason)
        assertEquals(contactAt + 360 * minute, plan.dueAt ?: -1L)
    }

    @Test
    fun `stops at max unanswered`() {
        val now = 9_000_000L
        val plan = ProactiveScheduler.plan(
            now = now,
            state = ProactiveState(unanswered = 3, lastContactAt = now - 300 * minute),
            event = event(now = now, lastActivityAt = now - 300 * minute, gaps = emptyList()),
            config = baseConfig,
            seed = "assistant",
        )
        assertFalse(plan.due)
        assertEquals("wait_for_reply", plan.reason)
    }

    @Test
    fun `daily budget blocks further messages`() {
        val now = 9_000_000L
        val plan = ProactiveScheduler.plan(
            now = now,
            state = ProactiveState(dailyDay = "2026-12-18", dailyDelivered = 6),
            event = event(now = now),
            config = baseConfig,
            seed = "assistant",
        )
        assertFalse(plan.due)
        assertEquals("daily_budget", plan.reason)
    }

    @Test
    fun `reply resets unanswered state`() {
        val replied = ProactiveScheduler.resetUnansweredIfReplied(
            ProactiveState(lastContactAt = 1_000L, unanswered = 2),
            lastUserMessageAt = 2_000L,
        )
        assertEquals(0, replied.unanswered)
        assertEquals(2_000L, replied.ackAt)

        val old = ProactiveScheduler.resetUnansweredIfReplied(
            ProactiveState(lastContactAt = 3_000L, unanswered = 2),
            lastUserMessageAt = 1_000L,
        )
        assertEquals(2, old.unanswered)
    }

    @Test
    fun `free mode falls back to configured period`() {
        val activityAt = 1_000_000L
        val now = activityAt + 250 * minute
        val plan = ProactiveScheduler.plan(
            now = now,
            state = ProactiveState(),
            event = event(now = now, lastActivityAt = activityAt, gaps = emptyList(), revision = "r2"),
            config = baseConfig,
            seed = "assistant",
        )
        assertTrue(plan.due)
        assertEquals(ProactiveMode.FREE, plan.mode)
        val dueAt = plan.dueAt!!
        val delay = dueAt - activityAt
        assertTrue(delay >= 153 * minute)
        assertTrue(delay <= 207 * minute)
    }

    @Test
    fun `minimum gap prevents rapid repeated wakes`() {
        val now = 5_000_000L
        val plan = ProactiveScheduler.plan(
            now = now,
            state = ProactiveState(lastWakeAt = now - 5 * minute),
            event = event(now = now, lastActivityAt = now - 5 * minute, gaps = emptyList()),
            config = baseConfig,
            seed = "assistant",
        )
        assertFalse(plan.due)
        assertEquals("cooldown", plan.reason)
    }

    @Test
    fun `active lease blocks concurrent execution`() {
        val now = 5_000_000L
        val plan = ProactiveScheduler.plan(
            now = now,
            state = ProactiveState(runningLeaseUntil = now + 2 * minute),
            event = event(now = now),
            config = baseConfig,
            seed = "assistant",
        )
        assertFalse(plan.due)
        assertEquals("lease_active", plan.reason)
    }

    @Test
    fun `plan is deterministic for the same inputs`() {
        val now = 5_000_000L
        val state = ProactiveState()
        val input = event(now = now, gaps = emptyList(), lastActivityAt = now - 200 * minute)
        val first = ProactiveScheduler.plan(now, state, input, baseConfig, "seed")
        val second = ProactiveScheduler.plan(now, state, input, baseConfig, "seed")
        assertEquals(first, second)
    }

    @Test
    fun `median handles odd and even samples`() {
        assertEquals(20.0, ProactiveScheduler.median(listOf(10L, 20L, 30L)), 0.001)
        assertEquals(15.0, ProactiveScheduler.median(listOf(10L, 20L)), 0.001)
        assertEquals(0.0, ProactiveScheduler.median(emptyList()), 0.001)
    }

    @Test
    fun `unitRandom is bounded and stable`() {
        val a = ProactiveScheduler.unitRandom("seed", "conv", "rev", "idle")
        val b = ProactiveScheduler.unitRandom("seed", "conv", "rev", "idle")
        assertEquals(a, b, 0.0)
        assertTrue(a >= 0.0)
        assertTrue(a < 1.0)
    }

    @Test
    fun `normalizeForDedupe removes whitespace and punctuation`() {
        assertEquals("我回来啦", ProactiveScheduler.normalizeForDedupe(" 我 回 来 啦！！\n"))
    }

    @Test
    fun `duplicate proactive replies are skipped`() {
        assertTrue(
            ProactiveScheduler.isDuplicateProactiveReply(
                "我等了你一晚上，你怎么还不理我",
                listOf("我等了你一晚上，你怎么还不理我！"),
            )
        )
        assertFalse(
            ProactiveScheduler.isDuplicateProactiveReply(
                "我去倒杯水，你还没回我",
                listOf("我等了你一晚上，你怎么还不理我"),
            )
        )
    }

    @Test
    fun `retry that appends to an old reply is still a duplicate`() {
        val old = "我还是忍不住想来找你，刚才在你旁边坐了很久，看着你认真写字的样子，连时间都忘了。"
        assertTrue(ProactiveScheduler.isDuplicateProactiveReply("$old\n……你忙完记得看我一眼。", listOf(old)))
        assertTrue(
            ProactiveScheduler.isDuplicateProactiveReply(
                old.dropLast(2),
                listOf(old),
            )
        )
        assertFalse(ProactiveScheduler.isDuplicateProactiveReply("嗯。", listOf(old)))
        assertFalse(
            ProactiveScheduler.isDuplicateProactiveReply(
                "嗯，我在听呢，你不用急，慢慢把今天想告诉我的事情一件件说给我听。",
                listOf("嗯。"),
            )
        )
    }

    @Test
    fun `proactive request has no assistant chat turns to continue`() {
        val messages = ProactiveRequestBuilder.build(
            systemPrompt = "角色设定",
            idleMinutes = 90,
            unansweredCount = 0,
            mode = ProactiveMode.IDLE,
            recentUserTexts = listOf("我去上课了", "今晚想吃面"),
            previousProactiveTexts = listOf("这是一条正常回复，不该被送到用户简报里"),
        )
        assertEquals(listOf("system", "user"), messages.map { it.role })
        assertEquals("角色设定", messages.first().content)
        assertEquals(0, messages.count { it.role == "assistant" })
        assertTrue(messages.last().content.contains("这不是洛卡刚发来的消息"))
        assertTrue(messages.last().content.contains("洛卡：我去上课了"))
        assertTrue(messages.last().content.contains("洛卡：今晚想吃面"))
        assertTrue(messages.last().content.contains("[PASS]"))
        assertFalse(messages.last().content.contains("这是一条正常回复"))
    }

    @Test
    fun `proactive briefing only lists short previous proactive openers`() {
        val previous = "まだ起きてるかな。さっきから窓の外を見てたんだ。" + "ずっとそうしていた。".repeat(3)
        val messages = ProactiveRequestBuilder.build(
            systemPrompt = "角色",
            idleMinutes = 180,
            unansweredCount = 1,
            mode = ProactiveMode.FREE,
            recentUserTexts = emptyList(),
            previousProactiveTexts = listOf(previous),
        )
        val briefing = messages.last().content
        assertTrue(briefing.contains("不要接着写、改写或复用"))
        assertTrue(briefing.contains("已经连续主动发了1条"))
        assertFalse(briefing.contains(previous))
        assertTrue(briefing.contains("…\n</最近背景>"))
    }

    @Test
    fun `proactive briefing shortens and flattens user background`() {
        val longText = "第一行\n第二行 " + "很长".repeat(200)
        val briefing = ProactiveRequestBuilder.buildBriefing(
            idleMinutes = 30,
            unansweredCount = 0,
            mode = ProactiveMode.FREE,
            recentUserTexts = listOf(longText),
        )
        assertFalse(briefing.contains("\n第二行"))
        assertTrue(briefing.contains("- 洛卡：第一行 第二行 很长"))
        assertFalse(briefing.contains(longText))
        assertTrue(briefing.contains("以上只是话题提示"))
    }

    @Test
    fun `short check-ins are brief colloquial questions in both languages`() {
        val chinese = ProactiveReplyComposer.candidatesFor(0, emptyList())
        val japanese = ProactiveReplyComposer.candidatesFor(
            0,
            listOf("「……今日は何してた？」\n「……今天做了什么？」"),
        )
        assertTrue(chinese.isNotEmpty())
        assertTrue(japanese.isNotEmpty())
        for (candidate in chinese + japanese) {
            assertTrue(candidate.isNotBlank())
            assertTrue(candidate.length <= ProactiveReplyComposer.MAX_CHARS)
            assertFalse(candidate.contains("[PASS]"))
            for (line in candidate.lines()) {
                assertTrue(line.trim().isNotEmpty())
            }
        }
        assertTrue(chinese.any { it.contains("在干嘛") })
        assertTrue(chinese.any { it.contains("去哪了") })
        assertTrue(chinese.none { it.contains("「") })
        assertTrue(japanese.all { it.startsWith("「") && it.contains("」\n「") })
        assertTrue(japanese.any { it.contains("何してる") && it.contains("在干嘛") })
    }

    @Test
    fun `short check-ins rotate past recent proactive messages`() {
        val recent = mutableListOf<String>()
        val picked = mutableSetOf<String>()
        repeat(10) {
            val reply = ProactiveReplyComposer.compose(
                assistantId = "assistant",
                lastActivityAt = 1_000_000L,
                unansweredCount = 0,
                recentAssistantTexts = recent.toList(),
            )
            assertTrue("short check-in should not repeat: $reply", picked.add(reply))
            assertTrue(reply.length <= ProactiveReplyComposer.MAX_CHARS)
            recent.add(reply)
        }
        assertEquals(10, picked.size)
    }

    @Test
    fun `unanswered check-ins use the follow-up wording`() {
        val first = ProactiveReplyComposer.candidatesFor(0, emptyList()).toSet()
        val followUp = ProactiveReplyComposer.candidatesFor(1, emptyList())
        assertTrue(followUp.isNotEmpty())
        assertTrue((followUp.toSet() - first).isNotEmpty())
        assertTrue(followUp.none { it in first })
        assertTrue(followUp.any { it.contains("理我") || it.contains("还在忙") || it.contains("回我") })
    }
}
