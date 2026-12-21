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
    fun `near duplicate and self continuation of the last assistant message are skipped`() {
        assertTrue(
            ProactiveScheduler.isDuplicateProactiveReply(
                "等了你一整晚，怎么还不理我",
                listOf("我等了你一晚上，你怎么还不理我！"),
            )
        )
        assertTrue(
            ProactiveScheduler.isDuplicateProactiveReply(
                "晚安，睡吧，明天记得吃早饭。",
                listOf("晚安，睡吧，明天见。"),
            )
        )
        assertFalse(
            ProactiveScheduler.isDuplicateProactiveReply(
                "睡了吗？外面下雪了",
                listOf("我等了你一晚上，你怎么还不理我！"),
            )
        )
    }

    @Test
    fun `near repeat of an older assistant message is skipped too`() {
        assertTrue(
            ProactiveScheduler.isDuplicateProactiveReply(
                "我去倒杯水，你还没回我呀",
                listOf("我去倒杯水，你还没回我", "今天天气不错，出去走走吗？"),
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
    fun `a snippet lifted from a long earlier reply is skipped`() {
        val oldReply = "我把窗边的灯留着了，又把你上次落在沙发上的围巾叠好放在扶手。厨房里温着一杯牛奶，你要是醒得晚就别急着喝，先看看窗外有没有下雪。阳台上的风铃刚才响了几声，我顺手把晾着的衣服收了回来。"
        assertTrue(
            ProactiveScheduler.isDuplicateProactiveReply(
                "今晚风有点凉，我把窗边的灯留着了，顺便给阳台的花浇了水，叶子比昨天精神。",
                listOf(oldReply),
            )
        )
    }

    @Test
    fun `a shorter message contained in an old long reply is skipped`() {
        val oldReply = "我把窗边的灯留着了，又把你上次落在沙发上的围巾叠好放在扶手。厨房里温着一杯牛奶，你要是醒得晚就别急着喝，先看看窗外有没有下雪。阳台上的风铃刚才响了几声，我顺手把晾着的衣服收了回来。"
        assertTrue(
            ProactiveScheduler.isDuplicateProactiveReply(
                "厨房里温着一杯牛奶，你要是醒得晚就别急着喝。",
                listOf(oldReply),
            )
        )
    }

    @Test
    fun `a new thought that happens to share a few common words is allowed`() {
        val oldReply = "我把窗边的灯留着了，又把你上次落在沙发上的围巾叠好放在扶手。厨房里温着一杯牛奶，你要是醒得晚就别急着喝，先看看窗外有没有下雪。阳台上的风铃刚才响了几声，我顺手把晾着的衣服收了回来。"
        assertFalse(
            ProactiveScheduler.isDuplicateProactiveReply(
                "茶壶在桌上还温着，我切了几片苹果，等你回来一起吃。",
                listOf(oldReply),
            )
        )
    }
}
