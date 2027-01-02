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
    fun `idle mode waits for median gap then fires`() {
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
        assertTrue(dueAt >= activityAt + 60 * minute)
        assertTrue(dueAt <= activityAt + 80 * minute)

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
    fun `configured interval is used as minimum gap in idle mode`() {
        val config = ProactiveConfig.forInterval(intervalMinutes = 120L, dailyLimit = 6)
        assertEquals(120L, config.minGapMinutes)
        assertEquals(120L, config.maxGapMinutes)
        assertEquals(120L, config.periodMinutes)

        val activityAt = 1_000_000L
        val early = activityAt + 30 * minute
        val earlyPlan = ProactiveScheduler.plan(
            now = early,
            state = ProactiveState(),
            event = event(now = early, lastActivityAt = activityAt),
            config = config,
            seed = "assistant",
        )
        // 以前 minGap/maxGap 仍是 12/80，这里 30 分钟就会 due；现在必须等到 120 分钟。
        assertEquals(ProactiveMode.IDLE, earlyPlan.mode)
        assertFalse(earlyPlan.due)
        assertEquals(activityAt + 120 * minute, earlyPlan.dueAt ?: -1L)

        val dueAt = earlyPlan.dueAt!!
        val duePlan = ProactiveScheduler.plan(
            now = dueAt,
            state = ProactiveState(),
            event = event(now = dueAt, lastActivityAt = activityAt),
            config = config,
            seed = "assistant",
        )
        assertTrue(duePlan.due)
        assertEquals(ProactiveMode.IDLE, duePlan.mode)
    }

    @Test
    fun `configured interval is the free mode lower bound and cooldown`() {
        val config = ProactiveConfig.forInterval(120L)
        val activityAt = 1_000_000L
        val freeNow = activityAt + 250 * minute
        val freePlan = ProactiveScheduler.plan(
            now = freeNow,
            state = ProactiveState(),
            event = event(now = freeNow, lastActivityAt = activityAt, gaps = emptyList(), revision = "r2"),
            config = config,
            seed = "assistant",
        )
        assertEquals(ProactiveMode.FREE, freePlan.mode)
        assertTrue(freePlan.due)
        val freeDelay = (freePlan.dueAt ?: -1L) - activityAt
        assertTrue(freeDelay >= 120 * minute)
        assertTrue(freeDelay <= 138 * minute)

        val wakeAt = 5_000_000L
        val cooling = ProactiveScheduler.plan(
            now = wakeAt + 30 * minute,
            state = ProactiveState(lastWakeAt = wakeAt),
            event = event(now = wakeAt + 30 * minute, lastActivityAt = wakeAt, gaps = emptyList()),
            config = config,
            seed = "assistant",
        )
        assertFalse(cooling.due)
        assertEquals("cooldown", cooling.reason)
        assertEquals(wakeAt + 120 * minute, cooling.dueAt ?: -1L)
    }

    @Test
    fun `unanswered backoff doubles the configured interval`() {
        val config = ProactiveConfig.forInterval(120L)
        val contactAt = 1_000_000L
        val now = contactAt + 200 * minute
        val plan = ProactiveScheduler.plan(
            now = now,
            state = ProactiveState(lastContactAt = contactAt, unanswered = 1),
            event = event(now = now, lastActivityAt = contactAt),
            config = config,
            seed = "assistant",
        )
        assertFalse(plan.due)
        assertEquals("backoff", plan.reason)
        assertEquals(contactAt + 240 * minute, plan.dueAt ?: -1L)
    }

    @Test
    fun `forInterval clamps tiny intervals to fifteen minutes`() {
        val config = ProactiveConfig.forInterval(1L, dailyLimit = 0)
        assertEquals(15L, config.minGapMinutes)
        assertEquals(15L, config.periodMinutes)
        assertEquals(80L, config.maxGapMinutes)
        assertEquals(1, config.dailyLimit)
    }
}
