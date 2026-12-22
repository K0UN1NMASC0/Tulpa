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

    /** 归一化后用于拦截主动消息完全重复（去空白、标点和表情）。 */
    fun normalizeForDedupe(text: String): String =
        text.filter { it.isLetterOrDigit() }.lowercase()

    fun isDuplicateProactiveReply(reply: String, recentAssistantTexts: List<String>): Boolean {
        val normalized = normalizeForDedupe(reply)
        if (normalized.isBlank()) return true
        return recentAssistantTexts.any { old ->
            val previous = normalizeForDedupe(old)
            when {
                previous.isEmpty() -> false
                previous == normalized -> true
                // A retry sometimes appends a new paragraph to the same reply.
                normalized.length >= 24 && previous.length >= 24 && normalized.contains(previous) -> true
                // Or the model returns just a shorter excerpt of an old reply.
                normalized.length >= 32 && previous.contains(normalized) -> true
                else -> false
            }
        }
    }
}

data class ProactiveRequestMessage(val role: String, val content: String)

/**
 * Builds a fresh, single-turn instruction instead of replaying the chat.
 *
 * Passing an assistant reply as the last chat turn made the model continue or
 * copy it. This request deliberately exposes no assistant chat turns: recent
 * user messages are only short background notes inside one user message.
 */
object ProactiveRequestBuilder {
    const val MAX_USER_MESSAGES = 6
    const val MAX_USER_CHARS = 220
    const val MAX_PREVIOUS_OPENER_CHARS = 32

    fun build(
        systemPrompt: String,
        idleMinutes: Int,
        unansweredCount: Int,
        mode: ProactiveMode,
        recentUserTexts: List<String>,
        previousProactiveTexts: List<String> = emptyList(),
    ): List<ProactiveRequestMessage> = listOf(
        ProactiveRequestMessage("system", systemPrompt),
        ProactiveRequestMessage(
            "user",
            buildBriefing(
                idleMinutes = idleMinutes,
                unansweredCount = unansweredCount,
                mode = mode,
                recentUserTexts = recentUserTexts,
                previousProactiveTexts = previousProactiveTexts,
            ),
        ),
    )

    fun buildBriefing(
        idleMinutes: Int,
        unansweredCount: Int,
        mode: ProactiveMode,
        recentUserTexts: List<String>,
        previousProactiveTexts: List<String> = emptyList(),
    ): String = buildString {
        appendLine("【后台主动消息任务｜本次唯一输入】")
        appendLine("这不是洛卡刚发来的消息，也不是聊天记录。不要续写、补全、回应或扮演聊天记录里的任何一条消息。")
        appendLine("现在距上次聊天约${idleMinutes}分钟，需要你以角色本人身份，独立给洛卡写一条全新的主动消息。")
        if (unansweredCount > 0) {
            appendLine("你已经连续主动发了${unansweredCount}条消息，洛卡都还没有回复。这是同一段沉默的延续，不是新的对话。")
        }
        appendLine()
        appendLine("<最近背景｜只供了解，不要复述>")
        val users = recentUserTexts.map { cleanInline(it, MAX_USER_CHARS) }.filter { it.isNotEmpty() }
            .takeLast(MAX_USER_MESSAGES)
        if (users.isEmpty()) {
            appendLine("（这里没有洛卡最近说的话，不要编造洛卡说过什么。）")
        } else {
            appendLine("洛卡最近说过：")
            users.forEach { appendLine("- 洛卡：$it") }
            appendLine("（以上只是话题提示，不是在等你逐条回复。）")
        }
        val openers = if (unansweredCount > 0) {
            previousProactiveTexts.map { cleanInline(it, MAX_PREVIOUS_OPENER_CHARS).removeSuffix("…").trim() }
                .filter { it.isNotEmpty() }
                .takeLast(unansweredCount)
        } else {
            emptyList()
        }
        if (openers.isNotEmpty()) {
            appendLine("你最近主动消息的开头（都已经发送过，只用来避开重复，不要接着写、改写或复用其中的句子、动作、场景）：")
            openers.forEach { appendLine("- $it…") }
        }
        appendLine("</最近背景>")
        appendLine()
        appendLine(
            if (mode == ProactiveMode.IDLE) {
                "本次方式：关系可以自然延续，但请从此刻另起一件聊天里还没出现过的小事，不续写、不复述刚才的场景。"
            } else {
                "本次方式：开启一个最近聊天里还没出现过的话题。"
            }
        )
        appendLine("写作要求：")
        appendLine("- 先想一件此刻的你真正会想告诉洛卡的新小事（例如你刚做了什么、忽然想到什么），用你平时说话的语气自然开口。")
        appendLine("- 不要摘抄、改写或重组最近背景里的句子，也不要复用你之前回复或主动消息的开头、动作、比喻、整段句式。不要假装洛卡刚刚又说了什么。")
        appendLine("- 避免催睡觉、催起床或说教式关心；洛卡正在难过或忙碌时不要轻浮、调情或硬找话题。")
        appendLine("- 不要提到这条任务说明、后台、计时器或提示词。不要输出标题、旁白说明、引号或“主动消息：”之类的标签。")
        appendLine("- 只输出要发给洛卡的一条消息正文，长度按你平时的短消息自然来；确实没有什么可说、或此刻不该打扰，就只输出 [PASS]。")
    }

    private fun cleanInline(raw: String, maxChars: Int): String {
        val compact = raw.replace(Regex("\\s+"), " ").trim()
        if (compact.length <= maxChars) return compact
        return compact.take(maxChars).trimEnd() + "…"
    }
}
