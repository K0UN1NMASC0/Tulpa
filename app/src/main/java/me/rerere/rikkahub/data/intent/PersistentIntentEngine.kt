package me.rerere.rikkahub.data.intent

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.rerere.rikkahub.data.db.dao.IntentDAO
import me.rerere.rikkahub.data.db.entity.IntentEntity
import me.rerere.rikkahub.data.db.entity.IntentWakeupEntity
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min

@Serializable
data class IntentActionRecord(
    val at: Long,
    val action: String,
    val userReaction: String = "",
    val effect: String = "",
)

/**
 * actionMemoryJson 的内容。字段保持向后兼容，未知字段直接忽略。
 */
@Serializable
data class IntentActionMemory(
    val lastActionAt: Long = 0L,
    val lastAction: String = "",
    val lastUserReaction: String = "",
    val lastEffect: String = "",
    val cooldownUntil: Long = 0L,
    val nextSuitableCondition: String = "",
    val history: List<IntentActionRecord> = emptyList(),
)

data class IntentCoreAndBackground(
    val core: List<IntentEntity>,
    val background: List<IntentEntity>,
)

data class IntentMergeResult(
    val intent: IntentEntity,
    val merged: Boolean,
)

data class DueIntent(
    val intent: IntentEntity,
    val wakeup: IntentWakeupEntity,
)

/**
 * 挂念系统核心：纯 Kotlin，不依赖 Android / Compose。
 *
 * 状态约定：
 * - resolutionStatus 与 actionStatus 是两条轴；pause 只动 actionStatus。
 * - sessionId 是隐私作用域。Tulpa 里统一传 assistantId；shared 对所有会话可见。
 * - 所有写操作在同一把 Mutex 里串行，避免同一次回复里并发工具调用互相覆盖。
 */
class PersistentIntentEngine(
    private val dao: IntentDAO,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true },
) {
    companion object {
        const val OPEN = "open"
        const val RESOLVED = "resolved"
        const val ARCHIVED = "archived"

        const val READY = "ready"
        const val PAUSED = "paused"
        const val COOLING = "cooling"
        const val SCHEDULED = "scheduled"
        const val STOPPED = "stopped"

        const val PRIVATE = "private"
        const val SHARED = "shared"

        const val PENDING = "pending"
        const val TRIGGERED = "triggered"
        const val CANCELLED = "cancelled"
        const val SKIPPED = "skipped"

        const val DEFAULT_COOLDOWN_MINUTES = 60
        const val MAX_CORE_INTENTS = 3
        private const val DAY_MS = 24 * 60 * 60_000L
        private const val HOUR_MS = 60 * 60_000L
        private const val MERGE_THRESHOLD = 0.55
    }

    private val mutex = Mutex()

    fun observeVisibleIntents(sessionId: String): Flow<List<IntentEntity>> =
        dao.observeVisibleIntents(sessionId)

    private fun isVisible(intent: IntentEntity, sessionId: String): Boolean =
        intent.visibility == SHARED || (intent.visibility == PRIVATE && intent.sessionId == sessionId)

    private fun clampUnit(value: Double): Double =
        if (value.isNaN()) 0.5 else value.coerceIn(0.0, 1.0)

    private fun Long?.positiveOrZero(): Long = this?.coerceAtLeast(0L) ?: 0L

    fun parseKeywords(intent: IntentEntity): List<String> = runCatching {
        json.decodeFromString<List<String>>(intent.keywordsJson)
    }.getOrDefault(emptyList())

    fun parseActionMemory(intent: IntentEntity): IntentActionMemory {
        if (intent.actionMemoryJson.isBlank()) return IntentActionMemory()
        return runCatching {
            json.decodeFromString<IntentActionMemory>(intent.actionMemoryJson)
        }.getOrDefault(IntentActionMemory())
    }

    /**
     * 重要度 + 紧迫度 + 钉选 + 唤醒临近度，减去长期无进展的衰减，
     * 并对 paused / cooling / stopped 与已解决状态降权。结果限制在 0..1。
     */
    fun computePriority(intent: IntentEntity, at: Long = now()): Double {
        var score = clampUnit(intent.importance) * 0.38 +
            clampUnit(intent.urgency) * 0.38 +
            if (intent.pinnedCore) 0.18 else 0.0

        val wakeAt = intent.nextWakeupAt
        if (wakeAt != null) {
            val untilWake = (wakeAt - at).coerceIn(0L, 24 * HOUR_MS)
            score += 0.12 * (1.0 - untilWake.toDouble() / (24 * HOUR_MS).toDouble())
        }

        val idleMs = (at - intent.lastProgressAt).positiveOrZero()
        val idleDays = idleMs.toDouble() / DAY_MS.toDouble()
        score -= 0.12 * min(idleDays, 14.0) / 14.0

        val cooldown = parseActionMemory(intent).cooldownUntil
        when (intent.actionStatus) {
            PAUSED -> score -= 0.35
            COOLING -> if (cooldown > at) score -= 0.22
            STOPPED -> score -= 0.50
        }
        when (intent.resolutionStatus) {
            RESOLVED -> score *= 0.10
            ARCHIVED -> score *= 0.05
        }
        return (score.coerceIn(0.0, 1.0) * 1000.0).toLong() / 1000.0
    }

    private fun withPriority(intent: IntentEntity, at: Long): IntentEntity =
        intent.copy(priorityScore = computePriority(intent, at))

    /** 冷却时间已过时把陈旧的 cooling 状态恢复为 ready / scheduled。 */
    private fun refreshCooling(intent: IntentEntity, at: Long): IntentEntity {
        if (intent.actionStatus != COOLING) return intent
        if (parseActionMemory(intent).cooldownUntil > at) return intent
        return intent.copy(
            actionStatus = if (intent.nextWakeupAt != null) SCHEDULED else READY,
        )
    }

    suspend fun listIntents(sessionId: String, at: Long = now()): List<IntentEntity> = mutex.withLock {
        dao.getAllIntents()
            .filter { isVisible(it, sessionId) }
            .map { withPriority(refreshCooling(it, at), at) }
            .sortedWith(
                compareBy<IntentEntity> {
                    when (it.resolutionStatus) {
                        OPEN -> 0
                        RESOLVED -> 1
                        else -> 2
                    }
                }.thenByDescending { it.priorityScore }.thenByDescending { it.updatedAt }
            )
    }

    /**
     * 隐私过滤后按当前分数排序，最多 3 条核心，其余只给后台一句话摘要。
     */
    suspend fun getCoreAndBackground(
        sessionId: String,
        at: Long = now(),
    ): IntentCoreAndBackground = mutex.withLock {
        val open = mutableListOf<IntentEntity>()
        for (stored in dao.getAllIntents()) {
            if (!isVisible(stored, sessionId)) continue
            val refreshed = refreshCooling(stored, at)
            if (refreshed.resolutionStatus != OPEN) {
                continue
            }
            val scored = withPriority(refreshed, at)
            if (scored != stored) dao.updateIntent(scored)
            open += scored
        }
        val sorted = open.sortedWith(
            compareByDescending<IntentEntity> { it.priorityScore }
                .thenByDescending { it.pinnedCore }
                .thenByDescending { it.updatedAt }
        )
        IntentCoreAndBackground(
            core = sorted.take(MAX_CORE_INTENTS),
            background = sorted.drop(MAX_CORE_INTENTS),
        )
    }

    /**
     * 用户当前消息提到归档挂念的关键词时，把它重新拉回 open / ready。
     */
    suspend fun reactivateArchivedByMessage(
        text: String,
        sessionId: String,
        at: Long = now(),
    ): List<IntentEntity> = mutex.withLock {
        if (text.isBlank()) return@withLock emptyList()
        val reactivated = mutableListOf<IntentEntity>()
        for (stored in dao.getAllIntents()) {
            if (stored.resolutionStatus != ARCHIVED || !isVisible(stored, sessionId)) continue
            val hit = parseKeywords(stored).any { keyword ->
                keyword.isNotBlank() && text.contains(keyword, ignoreCase = true)
            }
            if (!hit) continue
            val updated = withPriority(
                stored.copy(
                    resolutionStatus = OPEN,
                    actionStatus = READY,
                    stage = "reevaluating",
                    archivedAt = null,
                    resolvedAt = null,
                    endReason = "",
                    updatedAt = at,
                    lastProgressAt = at,
                ),
                at,
            )
            dao.updateIntent(updated)
            reactivated += updated
        }
        reactivated
    }

    // ---- 创建 / 更新 --------------------------------------------------------

    private fun textTokens(raw: String): Set<String> {
        val normalized = raw.lowercase().filter { it.isLetterOrDigit() }
        if (normalized.isBlank()) return emptySet()
        if (normalized.length == 1) return setOf(normalized)
        return (0 until normalized.length - 1)
            .map { normalized.substring(it, it + 2) }
            .toSet()
    }

    private fun similarity(a: IntentEntity, bTitle: String, bObjective: String, bKeywords: List<String>): Double {
        val aText = a.title + a.objectiveFact + parseKeywords(a).joinToString(" ")
        val bText = bTitle + bObjective + bKeywords.joinToString(" ")
        val left = textTokens(aText)
        val right = textTokens(bText)
        if (left.isEmpty() || right.isEmpty()) return 0.0
        val overlap = left.intersect(right).size
        val union = left.union(right).size
        val jaccard = overlap.toDouble() / union.toDouble()
        val keywordOverlap = if (bKeywords.any { k ->
                k.isNotBlank() && parseKeywords(a).any { it.equals(k, ignoreCase = true) }
            }
        ) 0.15 else 0.0
        val titleBonus = if (a.title.isNotBlank() && a.title.equals(bTitle, ignoreCase = true)) 0.35 else 0.0
        return (jaccard + keywordOverlap + titleBonus).coerceAtMost(1.0)
    }

    private fun mergeText(old: String, new: String): String {
        if (new.isBlank()) return old
        if (old.isBlank()) return new
        if (old.contains(new)) return old
        if (new.contains(old)) return new
        return "$old；$new".take(1200)
    }

    private fun normalKeywords(title: String, objectiveFact: String, keywords: List<String>): List<String> {
        val cleaned = keywords.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleaned.isNotEmpty()) return cleaned.take(24)
        val derived = mutableListOf<String>()
        if (title.isNotBlank()) derived += title.trim().take(40)
        if (objectiveFact.isNotBlank()) {
            objectiveFact.split(' ', '，', ',', '。', '；', ';', '、')
                .map { it.trim() }
                .filter { it.length in 2..20 }
                .take(5)
                .forEach { if (it !in derived) derived += it }
        }
        return derived
    }

    /**
     * 创建前先在可见的 open 挂念里找高重合项；命中则合并而不是越堆越多。
     */
    suspend fun createOrMerge(
        sessionId: String,
        title: String,
        objectiveFact: String = "",
        currentJudgment: String = "",
        currentIntent: String = "",
        originReason: String = "",
        actionStrategy: String = "",
        endCondition: String = "",
        importance: Double = 0.5,
        urgency: Double = 0.5,
        pinnedCore: Boolean = false,
        keywords: List<String> = emptyList(),
        visibility: String = PRIVATE,
        at: Long = now(),
    ): IntentMergeResult = mutex.withLock {
        require(title.isNotBlank()) { "title is required" }
        val vis = if (visibility == SHARED) SHARED else PRIVATE
        val scope = if (vis == SHARED) null else sessionId
        val normalizedKeywords = normalKeywords(title, objectiveFact, keywords)

        val best = dao.getAllIntents()
            .filter { candidate ->
                if (candidate.resolutionStatus != OPEN) return@filter false
                // 合并只在同一可见域内发生：共享挂念只并共享，私人挂念只并自己的。
                if (vis == SHARED) {
                    candidate.visibility == SHARED
                } else {
                    candidate.visibility == PRIVATE && candidate.sessionId == sessionId
                }
            }
            .map { it to similarity(it, title, objectiveFact, normalizedKeywords) }
            .filter { it.second >= MERGE_THRESHOLD }
            .maxByOrNull { it.second }
            ?.first

        if (best != null) {
            val mergedKeywords = (parseKeywords(best) + normalizedKeywords).distinct().take(24)
            val merged = best.copy(
                objectiveFact = mergeText(best.objectiveFact, objectiveFact),
                currentJudgment = currentJudgment.ifBlank { best.currentJudgment },
                currentIntent = currentIntent.ifBlank { best.currentIntent },
                originReason = best.originReason.ifBlank { originReason },
                actionStrategy = actionStrategy.ifBlank { best.actionStrategy },
                endCondition = endCondition.ifBlank { best.endCondition },
                importance = maxOf(best.importance, clampUnit(importance)),
                urgency = maxOf(best.urgency, clampUnit(urgency)),
                pinnedCore = best.pinnedCore || pinnedCore,
                keywordsJson = json.encodeToString(mergedKeywords),
                updatedAt = at,
                lastProgressAt = at,
            )
            val saved = withPriority(merged, at)
            dao.updateIntent(saved)
            return@withLock IntentMergeResult(saved, merged = true)
        }

        var created = IntentEntity(
            id = newId(),
            title = title.trim(),
            objectiveFact = objectiveFact.trim(),
            currentJudgment = currentJudgment.trim(),
            currentIntent = currentIntent.trim(),
            originReason = originReason.trim(),
            actionStrategy = actionStrategy.trim(),
            endCondition = endCondition.trim(),
            actionMemoryJson = "",
            resolutionStatus = OPEN,
            actionStatus = READY,
            stage = "created",
            importance = clampUnit(importance),
            urgency = clampUnit(urgency),
            pinnedCore = pinnedCore,
            keywordsJson = json.encodeToString(normalizedKeywords),
            visibility = vis,
            sessionId = scope,
            createdAt = at,
            updatedAt = at,
            lastProgressAt = at,
        )
        created = withPriority(created, at)
        dao.insertIntent(created)
        IntentMergeResult(created, merged = false)
    }

    private suspend fun accessible(id: String, sessionId: String): IntentEntity? =
        dao.getIntent(id)?.takeIf { isVisible(it, sessionId) }

    suspend fun update(
        id: String,
        sessionId: String,
        title: String? = null,
        objectiveFact: String? = null,
        currentJudgment: String? = null,
        currentIntent: String? = null,
        actionStrategy: String? = null,
        endCondition: String? = null,
        importance: Double? = null,
        urgency: Double? = null,
        pinnedCore: Boolean? = null,
        keywords: List<String>? = null,
        at: Long = now(),
    ): IntentEntity? = mutex.withLock {
        val existing = accessible(id, sessionId) ?: return@withLock null
        val changedJudgment = currentJudgment != null && currentJudgment != existing.currentJudgment
        val changedIntent = currentIntent != null && currentIntent != existing.currentIntent
        val changed = existing.copy(
            title = title ?: existing.title,
            objectiveFact = objectiveFact ?: existing.objectiveFact,
            currentJudgment = currentJudgment ?: existing.currentJudgment,
            currentIntent = currentIntent ?: existing.currentIntent,
            actionStrategy = actionStrategy ?: existing.actionStrategy,
            endCondition = endCondition ?: existing.endCondition,
            importance = importance?.let { clampUnit(it) } ?: existing.importance,
            urgency = urgency?.let { clampUnit(it) } ?: existing.urgency,
            pinnedCore = pinnedCore ?: existing.pinnedCore,
            keywordsJson = keywords?.let {
                json.encodeToString(
                    normalKeywords(
                        title ?: existing.title,
                        objectiveFact ?: existing.objectiveFact,
                        it,
                    )
                )
            } ?: existing.keywordsJson,
            stage = if (changedJudgment || changedIntent) "reevaluating" else existing.stage,
            lastProgressAt = if (changedJudgment || changedIntent) at else existing.lastProgressAt,
            updatedAt = at,
        )
        val saved = withPriority(changed, at)
        dao.updateIntent(saved)
        saved
    }

    // ---- 行动与冷却 ---------------------------------------------------------

    suspend fun recordAction(
        id: String,
        sessionId: String,
        action: String,
        userReaction: String = "",
        effect: String = "",
        cooldownMinutes: Int = DEFAULT_COOLDOWN_MINUTES,
        nextCondition: String = "",
        at: Long = now(),
    ): IntentEntity? = mutex.withLock {
        require(action.isNotBlank()) { "action_taken is required" }
        val existing = accessible(id, sessionId) ?: return@withLock null
        val minutes = cooldownMinutes.coerceAtLeast(0)
        val cooldownUntil = at + minutes * 60_000L
        val twoOld = parseActionMemory(existing)
        val nextMemory = twoOld.copy(
            lastActionAt = at,
            lastAction = action.trim(),
            lastUserReaction = userReaction.trim(),
            lastEffect = effect.trim(),
            cooldownUntil = cooldownUntil,
            nextSuitableCondition = nextCondition.trim(),
            history = (twoOld.history + IntentActionRecord(
                at = at,
                action = action.trim(),
                userReaction = userReaction.trim(),
                effect = effect.trim(),
            )).takeLast(20),
        )
        val status = when {
            minutes > 0 -> COOLING
            existing.nextWakeupAt != null -> SCHEDULED
            else -> READY
        }
        val updated = withPriority(
            existing.copy(
                actionMemoryJson = json.encodeToString(nextMemory),
                actionStatus = status,
                stage = "feedback",
                updatedAt = at,
                lastProgressAt = at,
            ),
            at,
        )
        dao.updateIntent(updated)
        updated
    }

    // ---- 唤醒 ---------------------------------------------------------------

    private suspend fun scheduleWakeupLocked(
        id: String,
        sessionId: String,
        triggerAt: Long,
        planNote: String,
        at: Long,
    ): IntentWakeupEntity? {
        val existing = accessible(id, sessionId) ?: return null
        require(existing.resolutionStatus == OPEN) { "intent $id is not open" }
        require(existing.actionStatus != PAUSED && existing.actionStatus != STOPPED) {
            "intent $id is ${existing.actionStatus}; resume it before scheduling"
        }
        require(triggerAt > at) { "trigger_at must be in the future" }
        dao.resolvePendingWakeups(id, CANCELLED, "被新的唤醒替换", at)
        val wakeup = IntentWakeupEntity(
            id = newId(),
            intentId = id,
            sessionId = if (existing.visibility == PRIVATE) existing.sessionId else null,
            triggerAt = triggerAt,
            planNote = planNote.trim(),
            status = PENDING,
            createdAt = at,
            updatedAt = at,
        )
        dao.insertWakeup(wakeup)
        val updated = withPriority(
            existing.copy(
                nextWakeupAt = triggerAt,
                actionStatus = if (parseActionMemory(existing).cooldownUntil > at) COOLING else SCHEDULED,
                updatedAt = at,
            ),
            at,
        )
        dao.updateIntent(updated)
        return wakeup
    }

    suspend fun scheduleWakeup(
        id: String,
        sessionId: String,
        triggerAt: Long,
        planNote: String = "",
        at: Long = now(),
    ): IntentWakeupEntity? = mutex.withLock {
        scheduleWakeupLocked(id, sessionId, triggerAt, planNote, at)
    }

    suspend fun rescheduleWakeup(
        id: String,
        sessionId: String,
        triggerAt: Long,
        planNote: String = "",
        at: Long = now(),
    ): IntentWakeupEntity? = mutex.withLock {
        scheduleWakeupLocked(id, sessionId, triggerAt, planNote, at)
    }

    suspend fun cancelWakeup(
        id: String,
        sessionId: String,
        reason: String = "",
        at: Long = now(),
    ): IntentEntity? = mutex.withLock {
        val existing = accessible(id, sessionId) ?: return@withLock null
        dao.resolvePendingWakeups(id, CANCELLED, reason.ifBlank { "已取消唤醒" }, at)
        val cooldownActive = parseActionMemory(existing).cooldownUntil > at
        val status = when (existing.actionStatus) {
            SCHEDULED -> if (cooldownActive) COOLING else READY
            else -> existing.actionStatus
        }
        val updated = withPriority(
            existing.copy(nextWakeupAt = null, actionStatus = status, updatedAt = at),
            at,
        )
        dao.updateIntent(updated)
        updated
    }

    /**
     * 取走到期唤醒。只会处理属于 sessionId 的挂念：
     * - 其他作用域的私人挂念原样不动，等它自己的会话来取；
     * - paused / stopped / 已解决 / 冷却中都只跳过本次唤醒，绝不触发；
     * - 真正到期的标为 triggered，挂念变为 ready / acting 并返回给 Worker。
     */
    suspend fun pollDueWakeups(sessionId: String, at: Long = now()): List<DueIntent> = mutex.withLock {
        val due = mutableListOf<DueIntent>()
        for (wakeup in dao.getDueWakeups(at)) {
            val stored = dao.getIntent(wakeup.intentId)
            if (stored == null) {
                dao.updateWakeup(
                    wakeup.copy(status = SKIPPED, resultNote = "挂念已不存在", updatedAt = at)
                )
                continue
            }
            // 隐私隔离：不属于此会话的私人挂念绝不触碰。
            if (!isVisible(stored, sessionId)) continue
            if (wakeup.sessionId != null && wakeup.sessionId != sessionId) continue

            val memory = parseActionMemory(stored)
            val blockedReason = when {
                stored.resolutionStatus != OPEN -> "挂念已不在进行中"
                stored.actionStatus == PAUSED -> "挂念已暂缓，跳过唤醒"
                stored.actionStatus == STOPPED -> "挂念已停止，跳过唤醒"
                memory.cooldownUntil > at -> "仍在冷却期，跳过本次唤醒"
                else -> null
            }
            if (blockedReason != null) {
                dao.updateWakeup(
                    wakeup.copy(status = SKIPPED, resultNote = blockedReason, updatedAt = at)
                )
                val blocked = withPriority(
                    stored.copy(
                        nextWakeupAt = null,
                        actionStatus = when {
                            stored.resolutionStatus != OPEN -> stored.actionStatus
                            stored.actionStatus == SCHEDULED && memory.cooldownUntil > at -> COOLING
                            else -> stored.actionStatus
                        },
                        updatedAt = at,
                    ),
                    at,
                )
                dao.updateIntent(blocked)
                continue
            }

            val triggered = wakeup.copy(
                status = TRIGGERED,
                resultNote = "到期，已交给主动消息流程判断",
                updatedAt = at,
            )
            dao.updateWakeup(triggered)
            val updated = withPriority(
                stored.copy(
                    nextWakeupAt = null,
                    actionStatus = READY,
                    stage = "acting",
                    lastProgressAt = at,
                    updatedAt = at,
                ),
                at,
            )
            dao.updateIntent(updated)
            due += DueIntent(updated, triggered)
        }
        due
    }

    // ---- 双轨状态：pause 不动 resolutionStatus --------------------------------

    suspend fun pause(
        id: String,
        sessionId: String,
        reason: String = "",
        at: Long = now(),
    ): IntentEntity? = mutex.withLock {
        val existing = accessible(id, sessionId) ?: return@withLock null
        dao.resolvePendingWakeups(id, SKIPPED, "挂念已暂缓，不触发唤醒", at)
        val updated = withPriority(
            existing.copy(
                actionStatus = PAUSED,
                stage = if (existing.resolutionStatus == OPEN) "observing" else existing.stage,
                pauseReason = reason.ifBlank { "已暂缓行动" },
                nextWakeupAt = null,
                updatedAt = at,
            ),
            at,
        )
        dao.updateIntent(updated)
        updated
    }

    suspend fun resume(
        id: String,
        sessionId: String,
        at: Long = now(),
    ): IntentEntity? = mutex.withLock {
        val existing = accessible(id, sessionId) ?: return@withLock null
        require(existing.resolutionStatus == OPEN) { "intent $id is ${existing.resolutionStatus}, cannot resume" }
        val cooldownActive = parseActionMemory(existing).cooldownUntil > at
        val updated = withPriority(
            existing.copy(
                actionStatus = if (cooldownActive) COOLING else READY,
                stage = "observing",
                pauseReason = "",
                updatedAt = at,
            ),
            at,
        )
        dao.updateIntent(updated)
        updated
    }

    suspend fun resolve(
        id: String,
        sessionId: String,
        reason: String = "",
        at: Long = now(),
    ): IntentEntity? = mutex.withLock {
        val existing = accessible(id, sessionId) ?: return@withLock null
        dao.resolvePendingWakeups(id, CANCELLED, "挂念已解决：${reason.ifBlank { "达成结束条件" }}", at)
        val updated = withPriority(
            existing.copy(
                resolutionStatus = RESOLVED,
                actionStatus = STOPPED,
                stage = "resolved",
                endReason = reason,
                resolvedAt = at,
                archivedAt = null,
                nextWakeupAt = null,
                updatedAt = at,
                lastProgressAt = at,
            ),
            at,
        )
        dao.updateIntent(updated)
        updated
    }

    suspend fun archive(
        id: String,
        sessionId: String,
        reason: String = "",
        at: Long = now(),
    ): IntentEntity? = mutex.withLock {
        val existing = accessible(id, sessionId) ?: return@withLock null
        dao.resolvePendingWakeups(id, CANCELLED, "挂念已归档", at)
        val updated = withPriority(
            existing.copy(
                resolutionStatus = ARCHIVED,
                actionStatus = STOPPED,
                stage = "archived",
                endReason = reason,
                archivedAt = at,
                resolvedAt = null,
                nextWakeupAt = null,
                updatedAt = at,
            ),
            at,
        )
        dao.updateIntent(updated)
        updated
    }

    suspend fun delete(id: String, sessionId: String): Boolean = mutex.withLock {
        if (accessible(id, sessionId) == null) return@withLock false
        dao.deleteIntent(id) > 0
    }

    // ---- 提示词 -------------------------------------------------------------

    private fun oneLine(raw: String, limit: Int): String =
        raw.replace('\n', ' ').replace('\r', ' ').replace('<', '＜').replace('>', '＞')
            .trim().take(limit)

    private fun renderCore(intent: IntentEntity, due: Boolean): String = buildString {
        appendLine("- id: ${intent.id} | 标题: ${oneLine(intent.title, 80)}")
        fun field(label: String, value: String, limit: Int = 300) {
            if (value.isNotBlank()) appendLine("  $label: ${oneLine(value, limit)}")
        }
        field("客观事实", intent.objectiveFact)
        field("当前判断", intent.currentJudgment)
        field("当前意图", intent.currentIntent)
        field("行动策略", intent.actionStrategy)
        field("结束条件", intent.endCondition, 180)
        field("产生原因", intent.originReason, 180)
        field("暂缓原因", intent.pauseReason, 120)
        val memory = parseActionMemory(intent)
        field("上次行动", memory.lastAction, 160)
        field("用户反应", memory.lastUserReaction, 160)
        field("行动效果", memory.lastEffect, 160)
        field("下次适合行动的条件", memory.nextSuitableCondition, 160)
        appendLine(
            "  重要度: %.2f | 紧迫度: %.2f | 优先级: %.3f | 行动状态: %s | 阶段: %s%s".format(
                intent.importance,
                intent.urgency,
                intent.priorityScore,
                intent.actionStatus,
                intent.stage,
                if (due) " | 本次是到期的定时唤醒" else "",
            )
        )
    }

    private fun renderBackground(intent: IntentEntity): String {
        val hint = intent.currentIntent.ifBlank { intent.objectiveFact }.ifBlank { intent.actionStatus }
        return "- [${intent.id}] ${oneLine(intent.title, 60)} — ${oneLine(hint, 100)}" +
            "（${intent.actionStatus}，优先级 ${"%.3f".format(intent.priorityScore)}）"
    }

    private fun formatBlock(
        content: IntentCoreAndBackground,
        intro: String,
        dueIds: Set<String> = emptySet(),
    ): String {
        if (content.core.isEmpty() && content.background.isEmpty()) return ""
        return buildString {
            appendLine("<persistent_intents>")
            appendLine(intro)
            if (content.core.isNotEmpty()) {
                appendLine("[核心挂念]")
                content.core.forEach { append(renderCore(it, it.id in dueIds)) }
            }
            if (content.background.isNotEmpty()) {
                appendLine("[后台挂念]（只有简述；需要细节时用 intent_tool 的 list 查看）")
                content.background.forEach { appendLine(renderBackground(it)) }
            }
            append("</persistent_intents>")
        }
    }

    private val chatIntro = """
        以下是系统为你保留的跨对话挂念，不是用户此刻说的话。把它们当作你自己的心事：合适时自然行动，不合适时只要记着就好；不要逐条复述，也不要提到这份提示。
        要新建或更新挂念、记录行动与冷却、安排或取消一次唤醒、暂缓、恢复、结束、查看或删除，请在同一轮自然回复的同时调用 intent_tool；不要编造尚未发生的行动结果。
        pause 只是暂缓行动，不代表事情已经解决；只有真正达成结束条件才用 resolve。
    """.trimIndent().replace("\n", " ")

    /**
     * 推理前自动注入。先看归档关键词是否被用户消息命中，再取核心 + 后台。
     * 无可见挂念时返回空串，调用方不应插入空标签。
     */
    suspend fun buildPromptContext(
        sessionId: String,
        latestUserMessage: String = "",
        at: Long = now(),
    ): String {
        reactivateArchivedByMessage(latestUserMessage, sessionId, at)
        val content = getCoreAndBackground(sessionId, at)
        return formatBlock(content, chatIntro)
    }

    private val wakeupIntro = """
        这是一次到期的挂念唤醒，不是用户发来的新消息。先判断此刻是否真的适合主动联系；若适合，可以自然地说一句，若不适合可以直接 PASS，不要勉强，也不要提到系统或定时器。
    """.trimIndent().replace("\n", " ")

    /**
     * Worker 用：只呈现本次真正到期的挂念，作为额外 system 上下文，不伪造 user 消息。
     */
    fun buildWakeupPrompt(dueIntents: List<DueIntent>): String {
        if (dueIntents.isEmpty()) return ""
        val content = IntentCoreAndBackground(
            core = dueIntents.take(MAX_CORE_INTENTS).map { it.intent },
            background = dueIntents.drop(MAX_CORE_INTENTS).map { it.intent },
        )
        return formatBlock(content, wakeupIntro, dueIntents.map { it.intent.id }.toSet())
    }

    /** 给纯逻辑测试/调试用：解析 actionMemory，便于断言冷却时间。 */
    fun cooldownUntil(intent: IntentEntity): Long = parseActionMemory(intent).cooldownUntil
}
