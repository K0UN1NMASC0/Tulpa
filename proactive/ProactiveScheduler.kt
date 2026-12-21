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
)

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
        if (event.lastActor == ProactiveActor.ASSISTANT &&
            unanswered == 0 &&
            gaps.size >= 2 &&
            state.lastWakeAt < event.lastActivityAt
        ) {
            val random = unitRandom(seed, event.conversationKey, "free", event.lastActivityAt.toString())
            val gapMinutes = (periodMinutes * (0.85 + 0.30 * random))
                .roundToLong()
                .coerceAtLeast(minGapMinutes)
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

    /** 归一化后用于拦截主动消息重复（去空白、标点和表情）。 */
    fun normalizeForDedupe(text: String): String =
        text.filter { it.isLetterOrDigit() }.lowercase()

    /**
     * 归一化文本的字符二元组 Dice 相似度。
     * 只用于主动消息：比完全相等宽松，能识别“换个说法把刚才那句再发一遍”。
     */
    fun proactiveReplySimilarity(first: String, second: String): Double {
        val a = normalizeForDedupe(first)
        val b = normalizeForDedupe(second)
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 1.0
        val aGrams = charBigrams(a)
        val bGrams = charBigrams(b)
        val shared = aGrams.count { it in bGrams }
        return 2.0 * shared / (aGrams.size + bGrams.size)
    }

    private fun charBigrams(text: String): Set<String> {
        if (text.length < 2) return setOf(text)
        return buildSet {
            for (i in 0 until text.length - 1) add(text.substring(i, i + 2))
        }
    }

    /** 候选里有百分之多少的二元组已经出现在旧消息里；不因旧消息更长而被稀释。 */
    private fun proactiveReplyContainment(candidate: String, old: String): Double {
        val candidateGrams = charBigrams(candidate)
        val oldGrams = charBigrams(old)
        return candidateGrams.count { it in oldGrams }.toDouble() / candidateGrams.size
    }

    private fun sharesLongPhrase(first: String, second: String, length: Int): Boolean {
        if (first.length < length || second.length < length) return false
        return (0..first.length - length).any { start ->
            second.contains(first.substring(start, start + length))
        }
    }

    // 最近一条 assistant 消息正是模型最容易“续写/重 roll”的对象，所以门槛更紧；
    // 更早的消息只拦截几乎原样重发的候选，避免把同主题的新关心误判成重复。
    private const val LAST_ASSISTANT_SIMILARITY = 0.55
    private const val EARLIER_ASSISTANT_SIMILARITY = 0.72
    // Dice 会被长消息稀释：从三行长回复里截一小段重发，分数可能很低。
    // 另外检查包含度和连续重合片段，专门拦住“旧长文里的一句又被拿出来发”。
    private const val LAST_ASSISTANT_CONTAINMENT = 0.65
    private const val EARLIER_ASSISTANT_CONTAINMENT = 0.80
    private const val MIN_CONTAINMENT_LENGTH = 8
    private const val REUSED_PHRASE_LENGTH = 8

    fun isDuplicateProactiveReply(reply: String, recentAssistantTexts: List<String>): Boolean {
        val normalized = normalizeForDedupe(reply)
        if (normalized.isBlank()) return true
        val recent = recentAssistantTexts.map(::normalizeForDedupe).filter { it.isNotBlank() }
        if (recent.any { it == normalized }) return true
        val last = recent.lastOrNull() ?: return false
        if (proactiveReplySimilarity(normalized, last) >= LAST_ASSISTANT_SIMILARITY) return true
        if (recent.any { sharesLongPhrase(normalized, it, REUSED_PHRASE_LENGTH) }) return true
        if (normalized.length < MIN_CONTAINMENT_LENGTH) return false
        if (proactiveReplyContainment(normalized, last) >= LAST_ASSISTANT_CONTAINMENT) return true
        return recent.dropLast(1).any {
            proactiveReplySimilarity(normalized, it) >= EARLIER_ASSISTANT_SIMILARITY ||
                proactiveReplyContainment(normalized, it) >= EARLIER_ASSISTANT_CONTAINMENT
        }
    }
}
