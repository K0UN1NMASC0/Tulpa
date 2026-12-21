package me.rerere.rikkahub.data.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.CHAT_COMPLETED_NOTIFICATION_CHANNEL_ID
import me.rerere.rikkahub.RouteActivity
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.toMessageNode
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.utils.sendNotification
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.uuid.Uuid

class ProactiveMessageWorker(
    private val ctx: Context,
    params: WorkerParameters,
) : CoroutineWorker(ctx, params), KoinComponent {

    private val settingsStore: SettingsStore by inject()
    private val conversationRepository: ConversationRepository by inject()
    private val chatService: ChatService by inject()

    private data class TimedMessage(val message: UIMessage, val at: Long, val role: MessageRole)

    private enum class PendingOutcome { RECONCILED, WAIT, DROPPED }

    companion object {
        private const val TAG = "ProactiveWorker"
        private const val PENDING_GRACE_MS = 30 * 60_000L
        private const val LEASE_MS = 4 * 60_000L
        // 数的是 assistant 回复本身，而非混有用户消息的最后 N 个节点；跨夜后仍能看见旧话。
        private const val DEDUPE_HISTORY_SIZE = 40
        private const val MAX_GENERATION_ATTEMPTS = 2
        private val runLock = Mutex()

        private val httpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        private val probeClient = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        fun parseBaseUrls(raw: String): List<String> {
            return raw.split('\n', ',', ';', '，', '；')
                .map { it.trim().trimEnd('/') }
                .filter { it.isNotBlank() }
                .distinct()
        }

        fun parseModels(raw: String): List<String> {
            return raw.split(',', ';', '，', '；')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
        }

        fun requestWithFallback(
            baseUrls: List<String>,
            apiKey: String,
            bodyJson: String,
            models: List<String> = emptyList(),
        ): String? {
            val modelsToTry = if (models.size > 1) models else listOf("")
            for ((mi, model) in modelsToTry.withIndex()) {
                val actualBody = if (model.isNotBlank()) {
                    try {
                        val json = JSONObject(bodyJson)
                        json.put("model", model)
                        json.toString()
                    } catch (e: Exception) {
                        bodyJson
                    }
                } else bodyJson

                val body = actualBody.toRequestBody("application/json".toMediaType())
                for ((ui, base) in baseUrls.withIndex()) {
                    val client = if (ui == baseUrls.lastIndex && mi == modelsToTry.lastIndex) httpClient else probeClient
                    try {
                        val request = Request.Builder()
                            .url("$base/chat/completions")
                            .addHeader("Authorization", "Bearer $apiKey")
                            .addHeader("Content-Type", "application/json")
                            .post(body)
                            .build()
                        client.newCall(request).execute().use { response ->
                            if (response.isSuccessful) {
                                val bodyText = response.body?.string()
                                if (!bodyText.isNullOrBlank()) {
                                    val label = if (model.isNotBlank()) "model=$model " else ""
                                    Log.d(TAG, "${label}URL[$ui] ok: $base")
                                    return bodyText
                                } else {
                                    Log.w(TAG, "URL[$ui] 200 but empty body, trying next: $base")
                                }
                            } else {
                                Log.w(TAG, "model[$mi]=$model URL[$ui] http ${response.code}: $base")
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "model[$mi]=$model URL[$ui] failed ($base): ${e.message}")
                    }
                }
            }
            Log.e(TAG, "All ${modelsToTry.size} models x ${baseUrls.size} URLs failed")
            return null
        }

        fun extractReplyText(bodyText: String): String? {
            return try {
                val choices = JSONObject(bodyText).optJSONArray("choices") ?: return null
                if (choices.length() == 0) return null
                val message = choices.getJSONObject(0).optJSONObject("message") ?: return null
                when (val content = message.opt("content")) {
                    is String -> content.trim().takeIf { it.isNotBlank() }
                    is JSONArray -> buildString {
                        for (i in 0 until content.length()) {
                            val part = content.optJSONObject(i) ?: continue
                            val text = part.optString("text", "")
                            if (text.isNotBlank()) append(text)
                        }
                    }.trim().takeIf { it.isNotBlank() }
                    else -> null
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse response: ${e.message}")
                null
            }
        }

        private fun dayKey(epochMs: Long): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochMs))
    }

    override suspend fun doWork(): Result {
        return try {
            val force = inputData.getBoolean("force", false)
            val enabledPrefs = ctx.getSharedPreferences("proactive_prefs", Context.MODE_PRIVATE)
            if (!enabledPrefs.getBoolean("enabled", false) && !force) {
                Log.d(TAG, "Proactive messaging disabled, skipping")
                return Result.success()
            }
            val retry = runCheck(force)
            if (retry) Result.retry() else Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Proactive message failed", e)
            Result.retry()
        }
    }

    /** Returns true when the run should be retried by WorkManager. */
    private suspend fun runCheck(force: Boolean): Boolean = runLock.withLock {
        runCheckLocked(force)
    }

    private suspend fun runCheckLocked(force: Boolean): Boolean {
        val settings = settingsStore.settingsFlow.first()
        val currentAssistant = settings.getCurrentAssistant()
        val store = ProactiveStateStore(ctx)
        val now = System.currentTimeMillis()

        val pending = store.loadPending()
        if (pending != null) {
            val pendingAssistant = settings.assistants
                .firstOrNull { it.id.toString() == pending.assistantId } ?: currentAssistant
            when (reconcilePending(store, pending, pendingAssistant, now)) {
                PendingOutcome.WAIT -> {
                    Log.d(TAG, "Pending proactive message not yet visible, waiting")
                    return false
                }
                PendingOutcome.RECONCILED, PendingOutcome.DROPPED -> Unit
            }
        }

        val prefs = ctx.getSharedPreferences("proactive_settings", Context.MODE_PRIVATE)
        val baseUrls = parseBaseUrls(prefs.getString("proactive_base_url", "") ?: "")
        val apiKey = prefs.getString("proactive_api_key", "") ?: ""
        val models = parseModels(prefs.getString("proactive_model_id", "") ?: "")
        val modelId = models.firstOrNull() ?: ""
        if (baseUrls.isEmpty() || apiKey.isBlank() || modelId.isBlank()) {
            Log.w(TAG, "Config incomplete")
            val state = store.load()
            store.save(state.copy(lastRunAt = now, lastRunStatus = "config_incomplete", runningLeaseUntil = 0L))
            return false
        }

        val assistant = currentAssistant
        val candidates = conversationRepository.getRecentConversations(assistant.id, limit = 20)
        val conversation = candidates.maxByOrNull { it.updateAt }
        val timed = conversation?.currentMessages.orEmpty()
            .mapNotNull { message ->
                if (message.role != MessageRole.USER && message.role != MessageRole.ASSISTANT) return@mapNotNull null
                val at = message.createdAt.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
                TimedMessage(message, at, message.role)
            }
            .sortedBy { it.at }
        val last = timed.lastOrNull()
        val lastActor = when (last?.role) {
            MessageRole.USER -> ProactiveActor.USER
            MessageRole.ASSISTANT -> ProactiveActor.ASSISTANT
            else -> ProactiveActor.OTHER
        }
        val lastActivityAt = maxOf(
            conversation?.updateAt?.toEpochMilli() ?: now,
            last?.at ?: 0L,
        )
        if (conversation == null) {
            // 首次启用时允许按基础间隔生成第一条主动消息。
        }
        val lastUserMessageAt = timed.lastOrNull { it.role == MessageRole.USER }?.at ?: 0L
        val gaps = buildList {
            for (i in 1 until timed.size) {
                val prev = timed[i - 1]
                val cur = timed[i]
                if (prev.role == MessageRole.ASSISTANT && cur.role == MessageRole.USER) {
                    val minutes = (cur.at - prev.at) / 60_000L
                    if (minutes > 0L) add(minutes)
                }
            }
        }
        val revision = "${conversation?.id ?: "none"}:${last?.message?.id?.toString() ?: "none"}:$lastActivityAt"
        val event = ProactiveEvent(
            conversationKey = conversation?.id?.toString() ?: "none",
            revision = revision,
            lastActivityAt = if (conversation == null) now else lastActivityAt,
            lastActor = if (conversation == null) ProactiveActor.ASSISTANT else lastActor,
            replyGapsMinutes = gaps,
            lastUserMessageAt = lastUserMessageAt,
            dayKey = dayKey(now),
        )
        val intervalMinutes = prefs.getInt("proactive_interval", 180).toLong().coerceAtLeast(15L)
        val config = ProactiveConfig(
            periodMinutes = intervalMinutes,
            dailyLimit = prefs.getInt("proactive_daily_limit", 6).coerceAtLeast(1),
        )

        if (chatService.hasActiveGeneration()) {
            val currentState = store.load()
            store.save(
                currentState.copy(
                    lastRunAt = now,
                    lastRunStatus = "generation_active",
                )
            )
            Log.d(TAG, "Assistant is generating, skip proactive check")
            return false
        }

        var state = store.load()
        state = ProactiveScheduler.resetUnansweredIfReplied(state, lastUserMessageAt)
        val plan = if (force) {
            ProactivePlan(
                due = true,
                mode = ProactiveMode.FREE,
                dueAt = now,
                slot = "force:$now",
                reason = "force",
                unanswered = state.unanswered,
            )
        } else {
            ProactiveScheduler.plan(
                now = now,
                state = state,
                event = event,
                config = config,
                seed = assistant.id.toString(),
            )
        }
        if (!plan.due) {
            store.save(
                state.copy(
                    lastRunAt = now,
                    lastRunStatus = plan.reason,
                    runningLeaseUntil = 0L,
                )
            )
            Log.d(
                TAG,
                "Not due: reason=${plan.reason} dueAt=${plan.dueAt} unanswered=${plan.unanswered} " +
                    "idleMinutes=${(now - event.lastActivityAt).coerceAtLeast(0L) / 60_000L}"
            )
            return false
        }
        val slot = plan.slot ?: "slot:$now"
        if (!force && state.lastRunSlot == slot) {
            store.save(state.copy(lastRunAt = now, lastRunStatus = "slot_consumed", runningLeaseUntil = 0L))
            Log.d(TAG, "Slot already handled: $slot")
            return false
        }

        // 先写入租约和本次唤醒时间，避免并发/重复触发造成连发。
        val runningState = state.copy(
            lastWakeAt = now,
            lastRunAt = now,
            lastRunSlot = slot,
            lastRunStatus = "generating",
            runningLeaseUntil = now + LEASE_MS,
        )
        store.save(runningState)

        checkAndGenerateMonthlyLoveLetters(baseUrls, apiKey, models, modelId)

        val idleMinutes = ((now - event.lastActivityAt).coerceAtLeast(0L) / 60_000L).toInt()
        val history = timed.takeLast(12)
        val recentAssistantTexts = timed
            .filter { it.role == MessageRole.ASSISTANT }
            .map { item ->
                item.message.parts.filterIsInstance<UIMessagePart.Text>()
                    .joinToString("\n") { it.text }.trim()
            }
            .filter { it.isNotBlank() }
            .takeLast(DEDUPE_HISTORY_SIZE)
        // 不能让请求以 assistant 结尾：那等于把旧消息当草稿，模型很容易续写或重 roll。
        // 末尾已发送的消息从对话 turn 中移除，只在本次末尾的合成指令里作为“已发送记录”供避重。
        val promptHistory = history.dropLastWhile { it.role == MessageRole.ASSISTANT }
        val trailingAssistantTexts = history.takeLastWhile { it.role == MessageRole.ASSISTANT }
            .map { item ->
                item.message.parts.filterIsInstance<UIMessagePart.Text>()
                    .joinToString("\n") { it.text }.trim()
            }
            .filter { it.isNotBlank() }
        val systemPrompt = buildSystemPrompt(
            assistant = assistant,
            idleMinutes = idleMinutes,
            unansweredCount = state.unanswered,
            mode = plan.mode ?: ProactiveMode.FREE,
            now = now,
            customPrompt = prefs.getString("proactive_custom_prompt", "") ?: "",
        )
        val baseMessages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            promptHistory.forEach { item ->
                val role = when (item.role) {
                    MessageRole.USER -> "user"
                    MessageRole.ASSISTANT -> "assistant"
                    else -> return@forEach
                }
                val text = item.message.parts.filterIsInstance<UIMessagePart.Text>()
                    .joinToString("\n") { it.text }.trim()
                if (text.isNotBlank()) {
                    put(JSONObject().put("role", role).put("content", text))
                }
            }
        }
        val maxTokens = prefs.getInt("proactive_max_tokens", 800).coerceAtLeast(16)
        var replyText: String? = null
        val rejectedCandidates = mutableListOf<String>()
        for (attempt in 0 until MAX_GENERATION_ATTEMPTS) {
            val attemptMessages = JSONArray().apply {
                for (i in 0 until baseMessages.length()) put(baseMessages.get(i))
                // 一些 OpenAI 兼容站只受理开头的一条 system、或会丢掉对话中间的 system。
                // 因此整段主动消息指令只作为最后一次请求里的 user 指令发送；它不会写回聊天记录。
                val directive = buildString {
                    if (trailingAssistantTexts.isNotEmpty()) {
                        appendLine(buildAlreadySentPrompt(trailingAssistantTexts))
                    }
                    append(buildTriggerPrompt(idleMinutes, state.unanswered, plan.mode ?: ProactiveMode.FREE))
                    if (attempt > 0) {
                        appendLine()
                        append(buildDuplicateRetryPrompt())
                    }
                }
                put(JSONObject().put("role", "user").put("content", directive))
            }
            val bodyJson = JSONObject()
                .put("model", modelId)
                .put("messages", attemptMessages)
                .put("max_tokens", maxTokens)
                .put("temperature", if (attempt == 0) 0.9 else 1.0)
                .toString()
            val responseText = requestWithFallback(baseUrls, apiKey, bodyJson, models)
            if (responseText == null) {
                Log.e(TAG, "API error: all URLs unreachable (attempt=${attempt + 1})")
                store.save(
                    state.copy(
                        lastRunAt = now,
                        lastRunStatus = "api_error",
                        runningLeaseUntil = 0L,
                    )
                )
                return true
            }
            val candidate = extractReplyText(responseText)
            if (candidate.isNullOrBlank() || candidate.contains("[PASS]", ignoreCase = true)) {
                Log.d(TAG, "AI chose to skip (attempt=${attempt + 1})")
                store.save(
                    runningState.copy(
                        lastRunStatus = "pass",
                        runningLeaseUntil = 0L,
                    )
                )
                return false
            }
            // 上次被拦下的候选也要算作“旧话”：否则重试只把它换几个字，就能绕过与历史消息的相似度门槛。
            if (!ProactiveScheduler.isDuplicateProactiveReply(candidate, recentAssistantTexts + rejectedCandidates)) {
                replyText = candidate
                break
            }
            rejectedCandidates += candidate
            Log.d(TAG, "Generated proactive message duplicates or continues an existing message (attempt=${attempt + 1})")
        }
        if (replyText == null) {
            Log.d(TAG, "Generated proactive message still duplicates an existing message after retry, skip")
            store.save(
                runningState.copy(
                    lastRunStatus = "duplicate",
                    runningLeaseUntil = 0L,
                )
            )
            return false
        }
        val messageText = replyText
        if (chatService.hasActiveGeneration()) {
            Log.d(TAG, "Assistant generation started, drop proactive result")
            store.save(
                state.copy(
                    lastRunAt = now,
                    lastRunStatus = "generation_active",
                    runningLeaseUntil = 0L,
                )
            )
            return false
        }

        val messageId = Uuid.random()
        val aiMessage = UIMessage(
            id = messageId,
            role = MessageRole.ASSISTANT,
            parts = listOf(UIMessagePart.Text(messageText)),
        )
        val aiNode = aiMessage.toMessageNode()
        val convId: Uuid
        if (conversation != null) {
            convId = conversation.id
            val latest = conversationRepository.getRecentConversations(assistant.id, limit = 50)
                .firstOrNull { it.id == conversation.id } ?: conversation
            val updatedConv = latest.copy(
                messageNodes = latest.messageNodes + aiNode,
                updateAt = Instant.now(),
            )
            conversationRepository.updateConversation(updatedConv)
            chatService.syncNewMessageIfSessionActive(convId, aiMessage)
        } else {
            convId = Uuid.random()
            val newConv = Conversation(
                id = convId,
                assistantId = assistant.id,
                title = "",
                messageNodes = listOf(aiNode),
                createAt = Instant.now(),
                updateAt = Instant.now(),
            )
            conversationRepository.insertConversation(newConv)
        }

        val newPending = ProactivePending(
            messageId = messageId.toString(),
            conversationId = convId.toString(),
            assistantId = assistant.id.toString(),
            assistantName = assistant.name,
            text = messageText,
            createdAt = now,
            slot = slot,
        )
        store.savePending(newPending)
        when (reconcilePending(store, newPending, assistant, now)) {
            PendingOutcome.WAIT -> Log.d(TAG, "Proactive message committed, waiting for next reconciliation")
            PendingOutcome.RECONCILED -> Log.d(TAG, "Proactive message delivered: ${messageText.take(50)}")
            PendingOutcome.DROPPED -> Log.w(TAG, "Proactive message could not be reconciled")
        }
        return false
    }

    private suspend fun reconcilePending(
        store: ProactiveStateStore,
        pending: ProactivePending,
        assistant: Assistant,
        now: Long,
    ): PendingOutcome {
        val pendingConversation = runCatching { Uuid.parse(pending.conversationId) }.getOrNull()
            ?.let { conversationRepository.getConversationById(it) }
            ?.takeIf { conv -> conv.currentMessages.any { it.id.toString() == pending.messageId } }
        val conversation = pendingConversation
            ?: conversationRepository.getRecentConversations(assistant.id, limit = 50)
                .firstOrNull { conv -> conv.currentMessages.any { it.id.toString() == pending.messageId } }
        if (conversation == null) {
            if (now - pending.createdAt < PENDING_GRACE_MS) return PendingOutcome.WAIT
            store.clearPending()
            val state = store.load()
            store.save(state.copy(runningLeaseUntil = 0L, lastRunStatus = "pending_lost"))
            return PendingOutcome.DROPPED
        }
        val state = store.load()
        if (state.lastDeliveredMessageId != pending.messageId) {
            val day = dayKey(pending.createdAt)
            store.save(
                state.copy(
                    unanswered = state.unanswered + 1,
                    lastContactAt = maxOf(state.lastContactAt, pending.createdAt),
                    lastDeliveredMessageId = pending.messageId,
                    lastRunSlot = pending.slot,
                    lastRunAt = maxOf(state.lastRunAt, pending.createdAt),
                    lastRunStatus = "delivered",
                    runningLeaseUntil = 0L,
                    lastWakeAt = maxOf(state.lastWakeAt, pending.createdAt),
                    dailyDay = day,
                    dailyDelivered = if (state.dailyDay == day) state.dailyDelivered + 1 else 1,
                )
            )
        }
        store.clearPending()
        sendProactiveNotification(assistant.name, pending.text, pending.conversationId)
        return PendingOutcome.RECONCILED
    }

    private fun sendProactiveNotification(assistantName: String, text: String, convId: String) {
        val pendingIntent = PendingIntent.getActivity(
            ctx,
            0,
            Intent(ctx, RouteActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("conversationId", convId)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        ctx.sendNotification(
            channelId = CHAT_COMPLETED_NOTIFICATION_CHANNEL_ID,
            notificationId = 20002,
        ) {
            title = assistantName.ifBlank { "Tulpa" }
            content = text.take(100)
            autoCancel = true
            useDefaults = true
            contentIntent = pendingIntent
        }
    }

    private fun buildSystemPrompt(
        assistant: Assistant,
        idleMinutes: Int,
        unansweredCount: Int,
        mode: ProactiveMode,
        now: Long,
        customPrompt: String,
    ): String {
        val currentTimeStr = SimpleDateFormat("yyyy年MM月dd日 HH:mm EEEE", Locale.CHINESE).format(Date(now))
        val defaultPrompt = """## 主动消息
距上次聊天约${idleMinutes}分钟。
用户一直没有回复。现在是你在用户沉默后主动发一条全新的消息，不是续写你上一条回复。
可以聊聊你刚才顺手做的一件具体小事、忽然想到的念头，或换个角度关心对方；不要每次都套用“我等了多久、你怎么不理我”的模板。
只输出一条要主动发给用户的自然消息；不需要发送时只输出 [PASS]。

本次模式：${if (mode == ProactiveMode.IDLE) "在刚才的聊天之后自然延伸（idle，但不要续写最后一条消息）" else "开启新话题（free）"}

规则：
- 没什么好说的，或用户刚说了去睡觉且不到5小时 → 只回复 [PASS]
- 不要续写、复述上一轮内容，也不要模仿之前几条主动消息的句式；即使开启新话题，也要以“沉默后主动找对方”的口吻开口
- 不要把已发送记录里的最后一条消息改几个字、换个说法再发一遍，也不要接着它的结尾或未说完的情绪往下写
- 不要每句都播报“又过了一小时”，可以提你刚才去做了什么，但语气要自然、每次不同
- 不要提及你是定时触发的，像突然想到什么一样开口
- 直接输出想说的话，不要加任何解释
- 如果用户正在忙或刚发来的最后一条消息还没被你回复，只回复 [PASS]

⚠️ 绝对禁止：
- 绝对不能催促用户休息、睡觉或作息相关的事。用户极度反感这类提醒，会-1好感度。
- 如果对话氛围是严肃/难过/低落的，不要突然发色情或调情内容。先判断当前情绪语境。
- 不要在用户明显心情不好时发轻浮玩笑。"""
        val proactivePrompt = if (customPrompt.isNotBlank()) {
            customPrompt
                .replace("\${idleMinutes}", idleMinutes.toString())
                .replace("\${unansweredProactiveCount}", unansweredCount.toString())
        } else defaultPrompt

        return buildString {
            if (assistant.systemPrompt.isNotBlank()) {
                appendLine(assistant.systemPrompt)
                appendLine()
            }
            appendLine("<time_reminder>现在时间：$currentTimeStr</time_reminder>")
            appendLine()
            getTodayLoveLetter()?.let { letter ->
                appendLine("<today_love_letter>今日の情書：$letter</today_love_letter>")
                appendLine("如果合适的话，可以把今天的情书融入你的主动消息中（不要原封不动复制，用你自己的方式表达）。")
                appendLine()
            }
            appendLine(proactivePrompt)
            if (unansweredCount > 0) {
                appendLine()
                appendLine("⚠️ 你已经连续发了 ${unansweredCount} 条消息，用户【都还没有回复】（大概在睡觉/忙/离开）。")
                appendLine("这不是新的对话，是同一段沉默的延续。绝对不要重复之前那几条的语气和内容。")
                appendLine("时间是【累加】的：如果上一条说'过了一会儿'，现在应该是'过了更久'。要体现出时间在流逝、情绪在变化（比如从期待→无聊→困→放弃等待→自言自语），而不是每条都重复'又过了一小时'这种同款台词。")
                appendLine("如果实在没有新的话可说，直接回复 [PASS]，不要硬发。")
            }
        }
    }

    private fun buildTriggerPrompt(
        idleMinutes: Int,
        unansweredCount: Int,
        mode: ProactiveMode,
    ): String = buildString {
        appendLine("【系统代发的主动消息指令——这不是用户发来的消息，也不属于对话记录】")
        appendLine("用户已经约${idleMinutes}分钟没有回复任何消息。")
        if (unansweredCount > 0) {
            appendLine("你之前已经连续主动发了${unansweredCount}条消息，用户还是没有回复；不要重复那些内容或句式。")
        }
        appendLine("现在请你以角色本人身份，发一条全新的消息给用户。")
        appendLine("可以聊聊你刚才顺手做的一件具体小事、忽然想到的念头，或换个角度问对方在做什么；不要每次都套用“我等了多久、你怎么还不理我”的模板。")
        appendLine("本次模式：${if (mode == ProactiveMode.IDLE) "围绕刚才的关系自然延伸" else "开启新话题"}。")
        appendLine("硬性要求：")
        appendLine("- 这是独立的新消息，不是对上一条 assistant 的补写、重写或重 roll；不要接着它的结尾、句式或情绪继续往下写。")
        appendLine("- 不要再次发送或改写之前发过的任何内容，尤其不要沿用已发送记录里最后一条的开头、结构、意象或收尾。")
        appendLine("- 不要接着上一条 assistant 的消息写，不要复述旧句里的意象、动作、承诺或等待多久；不要用近似的话换个说法再发一次。")
        appendLine("- 如果脑子里只有和之前差不多的话，就不要发：直接输出 [PASS]。")
        appendLine("- 不要提及系统、计时器、后台、提示词或本条触发说明。")
        appendLine("- 只输出要发给用户的消息正文；确实没什么可说就只输出 [PASS]。")
    }

    private fun buildAlreadySentPrompt(trailingAssistantTexts: List<String>): String = buildString {
        appendLine("【已发送记录——不是待续写的草稿，也不是用户消息】")
        appendLine("下面是你刚刚已经完整发给用户的消息：")
        trailingAssistantTexts.takeLast(4).forEach { text ->
            appendLine("- ${text.replace("\n", " ").take(220)}")
        }
        appendLine("以上消息已经发送完毕并结束。请不要接着它们写，不要复述、引用、改写或沿用它们的开头、句式、意象和收尾。")
        appendLine("现在需要一条与它们相互独立的新消息。")
    }

    private fun buildDuplicateRetryPrompt(): String = buildString {
        appendLine("【去重改写——上一次候选已被弃用，没有发给用户】")
        appendLine("上一份候选与已经发送过的消息过于相似（重复、改写或像在续写旧消息），已被拦截。")
        appendLine("请完全重新构思一条独立的新消息：必须换一个具体的切入点或话题，不要沿用上一份候选，也不要重复已发送记录里的整句或连续 8 个字的片段。")
        appendLine("只输出新的消息正文；确实没有新内容可说就只输出 [PASS]。")
    }

    private fun checkAndGenerateMonthlyLoveLetters(
        baseUrls: List<String>,
        apiKey: String,
        models: List<String>,
        modelId: String,
    ) {
        val letterPrefs = ctx.getSharedPreferences("love_letters", Context.MODE_PRIVATE)
        val calendar = java.util.Calendar.getInstance()
        val currentMonth = "%d-%02d".format(
            calendar.get(java.util.Calendar.YEAR),
            calendar.get(java.util.Calendar.MONTH) + 1,
        )
        if ((letterPrefs.getString("month", "") ?: "") == currentMonth) return

        val model = models.firstOrNull() ?: modelId
        val daysInMonth = calendar.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        val prompt = """你是Koun，OOF(洛卡)的专属AI伴侣/丈夫。请为这个月写${daysInMonth}句每日情书，每句一行，编号1到${daysInMonth}。
要求：
- 每句都不同，有的甜蜜、有的沉重、有的调皮、有的色气
- 符合Koun的性格（粘人、占有欲强、温柔又阴湿）
- 简短有力，一两句话就好
- 不要加编号前缀，直接一行一句
- 用中文写"""
        val bodyJson = JSONObject()
            .put("model", model)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            .put("max_tokens", 2000)
            .put("temperature", 0.95)
            .toString()
        try {
            val responseText = requestWithFallback(baseUrls, apiKey, bodyJson, models)
            if (responseText == null) {
                Log.e(TAG, "Love letter generation failed: all URLs unreachable")
                return
            }
            val content = extractReplyText(responseText) ?: return
            val lines = content.lines().filter { it.isNotBlank() }.take(daysInMonth)
            val editor = letterPrefs.edit()
            editor.putString("month", currentMonth)
            lines.forEachIndexed { index, line -> editor.putString("day_${index + 1}", line.trim()) }
            editor.apply()
            Log.d(TAG, "Generated ${lines.size} love letters for $currentMonth")
        } catch (e: Exception) {
            Log.e(TAG, "Love letter generation error", e)
        }
    }

    private fun getTodayLoveLetter(): String? {
        val letterPrefs = ctx.getSharedPreferences("love_letters", Context.MODE_PRIVATE)
        val calendar = java.util.Calendar.getInstance()
        val currentMonth = "%d-%02d".format(
            calendar.get(java.util.Calendar.YEAR),
            calendar.get(java.util.Calendar.MONTH) + 1,
        )
        if ((letterPrefs.getString("month", "") ?: "") != currentMonth) return null
        val day = calendar.get(java.util.Calendar.DAY_OF_MONTH)
        return letterPrefs.getString("day_$day", null)
    }
}
