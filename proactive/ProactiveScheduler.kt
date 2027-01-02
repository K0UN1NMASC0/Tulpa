package me.rerere.rikkahub.data.service

import kotlin.math.roundToLong

enum class ProactiveActor { USER, ASSISTANT, OTHER }

enum class ProactiveMode { IDLE, FREE }

data class ProactiveConfig(
    val minGapMinutes: Long = 12L,
    val maxGapMinutes: Long = 80L,
    val periodMinutes: Long = 180L,
    val maxUnanswered: Int = 3,
    val dailyLimit: Int = 6,
) {
    companion object {
        /**
         * 用设置页的「基础间隔（分钟）」构造调度配置。
         *
         * 基础间隔同时是：
         * - 最短间隔：冷却、IDLE 和 FREE 的硬下限，任何路径都不会早于它触发；
         * - 周期：没有历史回复间隔可参考时，按它做 0.85–1.15 倍的随机波动。
         *
         * 之前 Worker 只把基础间隔传给 periodMinutes，minGap/maxGap 仍是默认的 12/80，
         * 设置了 120 分钟仍会在 12–80 分钟内被 IDLE 路径触发。这里一起带上。
         */
        fun forInterval(intervalMinutes: Long, dailyLimit: Int = 6): ProactiveConfig {
            val interval = intervalMinutes.coerceAtLeast(15L)
            return ProactiveConfig(
                minGapMinutes = interval,
                maxGapMinutes = maxOf(80L, interval),
                periodMinutes = interval,
                dailyLimit = dailyLimit.coerceAtLeast(1),
            )
        }
    }
}

data class ProactiveState(
    val lastWakeAt: Long = 0L,
    val lastContactAt: Long = 0L,
    val unanswered: Int = 0,
    val ackAt: Long = 0L,
    val lastRunSlot: String = "",
    val lastRunAt: Long = 0L,
    val lastRunStatus: String = "",
    val runningLeaseUntil: Long = 0L,
    val lastDeliveredMessageId: String = "",
    val dailyDay: String = "",
    val dailyDelivered: Int = 0,
    // 主动消息本轮对应的源用户消息 id，用于与普通回复的「已处理标记」做幂等比对。
    val sourceUserMessageId: String = "",
    // 最近一次普通回复成功时标记的「已处理用户消息 id」及其时间。
    val handledUserMessageId: String = "",
    val handledUserMessageAt: Long = 0L,
)

data class ProactiveEvent(
    val conversationKey: String,
    val revision: String,
    val lastActivityAt: Long,
    val lastActor: ProactiveActor,
    val replyGapsMinutes: List<Long>,
    val lastUserMessageAt: Long,
    val dayKey: String,
)

data class ProactivePlan(
    val due: Boolean,
    val mode: ProactiveMode?,
    val dueAt: Long?,
    val slot: String?,
    val reason: String,
    val unanswered: Int,
)

object ProactiveScheduler {
    private const val MINUTE_MS = 60_000L

    fun resetUnansweredIfReplied(state: ProactiveState, lastUserMessageAt: Long): ProactiveState {
        if (state.lastContactAt > 0L && lastUserMessageAt > state.lastContactAt) {
            return state.copy(
                unanswered = 0,
                ackAt = maxOf(state.ackAt, lastUserMessageAt),
            )
        }
        return state
    }

    fun plan(
        now: Long,
        state: ProactiveState,
        event: ProactiveEvent,
        config: ProactiveConfig,
        seed: String,
    ): ProactivePlan {
        if (state.runningLeaseUntil > now) {
            return ProactivePlan(false, null, state.runningLeaseUntil, null, "lease_active", state.unanswered)
        }
        if (state.dailyDay == event.dayKey && state.dailyDelivered >= config.dailyLimit.coerceAtLeast(1)) {
            return ProactivePlan(false, null, null, null, "daily_budget", state.unanswered)
        }

        val unanswered = state.unanswered.coerceAtLeast(0)
        val minGapMinutes = config.minGapMinutes.coerceAtLeast(1L)
        val maxGapMinutes = maxOf(config.maxGapMinutes, minGapMinutes)
        val periodMinutes = config.periodMinutes.coerceAtLeast(1L)

        if (unanswered >= config.maxUnanswered.coerceAtLeast(1)) {
            return ProactivePlan(false, null, null, null, "wait_for_reply", unanswered)
        }
        if (event.lastActor == ProactiveActor.USER) {
            return ProactivePlan(false, null, null, null, "waiting_assistant", unanswered)
        }

        val factor = 1 shl unanswered.coerceIn(0, 5)
        val nextContactAt = if (state.lastContactAt > 0L && unanswered > 0) {
            state.lastContactAt + periodMinutes * factor * MINUTE_MS
        } else 0L
        val cooldownUntil = if (state.lastWakeAt > 0L) {
            state.lastWakeAt + minGapMinutes * MINUTE_MS
        } else 0L
        val gate = maxOf(nextContactAt, cooldownUntil)
        if (gate > 0L && now < gate) {
            val reason = if (nextContactAt > 0L && nextContactAt >= cooldownUntil) "backoff" else "cooldown"
            return ProactivePlan(false, null, gate, null, reason, unanswered)
        }

        val gaps = event.replyGapsMinutes.filter { it > 0L }.takeLast(7)
        val away = (now - event.lastActivityAt).coerceAtLeast(0L)
        if (event.lastActor == ProactiveActor.ASSISTANT &&
            unanswered == 0 &&
            gaps.size >= 2 &&
            away <= maxGapMinutes * MINUTE_MS &&
            state.lastWakeAt < event.lastActivityAt
        ) {
            val random = unitRandom(seed, event.conversationKey, event.revision, "idle")
            val gapMinutes = (median(gaps) * (3.0 + random))
                .roundToLong()
                .coerceIn(minGapMinutes, maxGapMinutes)
            val dueAt = event.lastActivityAt + gapMinutes * MINUTE_MS
            val slot = "idle:${event.revision}"
            return if (now >= dueAt) {
                ProactivePlan(true, ProactiveMode.IDLE, dueAt, slot, "idle_due", unanswered)
            } else {
                ProactivePlan(false, ProactiveMode.IDLE, dueAt, slot, "idle_recent", unanswered)
            }
        }

        if (event.lastActor != ProactiveActor.ASSISTANT) {
            return ProactivePlan(false, null, null, null, "wait_for_reply", unanswered)
        }

        val anchor = maxOf(event.lastActivityAt, state.lastWakeAt, state.lastContactAt)
        val random = unitRandom(seed, event.conversationKey, "free", anchor.toString())
        val delayMinutes = maxOf(
            minGapMinutes,
            (periodMinutes.toDouble() * factor * (0.85 + 0.30 * random)).roundToLong(),
        )
        val dueAt = anchor + delayMinutes * MINUTE_MS
        val slot = "free:$anchor"
        return if (now >= dueAt) {
            ProactivePlan(true, ProactiveMode.FREE, dueAt, slot, "free_due", unanswered)
        } else {
            ProactivePlan(false, ProactiveMode.FREE, dueAt, slot, "free_recent", unanswered)
        }
    }

    fun median(values: List<Long>): Double {
        val sorted = values.filter { it > 0L }.sorted()
        if (sorted.isEmpty()) return 0.0
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid].toDouble()
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        }
    }

    fun unitRandom(vararg parts: String): Double {
        var hash = 1469598103934665603L
        for (part in parts) {
            for (ch in part) {
                hash = hash xor ch.code.toLong()
                hash *= 1099511628211L
            }
            hash = hash xor 0x1fL
            hash *= 1099511628211L
        }
        val value = hash ushr 11
        return value.toDouble() / 9007199254740992.0
    }
}
