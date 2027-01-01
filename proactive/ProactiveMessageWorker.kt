package me.rerere.rikkahub.data.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.CHAT_COMPLETED_NOTIFICATION_CHANNEL_ID
import me.rerere.rikkahub.RouteActivity
import me.rerere.rikkahub.data.ai.transformers.StickerListTransformer
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.intent.DueIntent
import me.rerere.rikkahub.data.intent.PersistentIntentEngine
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.toMessageNode
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.service.ProactiveAppendResult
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
    private val intentEngine: PersistentIntentEngine by inject()

    private data class TimedMessage(val message: UIMessage, val at: Long, val role: MessageRole)

    private enum class PendingOutcome { RECONCILED, WAIT, DROPPED }

    companion object {
        private const val TAG = "ProactiveWorker"
        private const val PENDING_GRACE_MS = 30 * 60_000L
        private const val LEASE_MS = 4 * 60_000L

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
    private suspend fun runCheck(force: Boolean): Boolean {
        val settings = settingsStore.settingsFlow.first()
        val currentAssistant = settings.getCurrentAssistant()
        val store = ProactiveStateStore(ctx)
        val debug = ProactiveDebugStore(ctx)
        val now = System.currentTimeMillis()
        val triggerLabel = if (force) "manual_test" else "scheduled"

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
            debug.append(
                ProactiveDebugEntry(
                    timestamp = now,
                    source = "worker",
                    trigger = triggerLabel,
                    mode = "",
                    lastRole = "NONE",
                    lastUserReplied = false,
                    userMessageCount = 0,
                    outcome = "config_incomplete",
                    reason = "缺少 Base URL / API Key / 模型",
                )
            )
            return false
        }

        val assistant = currentAssistant
        // 到期挂念与普通主动消息共用这一条后台入口；总开关关闭时完全不轮询、不消费唤醒。
        val dueIntents: List<DueIntent> = if (settings.intentEnabled) {
            intentEngine.pollDueWakeups(sessionId = assistant.id.toString(), at = now)
        } else {
            emptyList()
        }
        if (dueIntents.isNotEmpty()) {
            Log.d(TAG, "Persistent intents due: count=${dueIntents.size}")
        }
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
        val lastRoleName = when (last?.role) {
            MessageRole.USER -> "USER"
            MessageRole.ASSISTANT -> "ASSISTANT"
            else -> "NONE"
        }
        val lastUserReplied = last?.role == MessageRole.ASSISTANT
        val userMessageCount = timed.count { it.role == MessageRole.USER }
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
        val config = ProactiveConfig.forInterval(
            intervalMinutes = intervalMinutes,
            dailyLimit = prefs.getInt("proactive_daily_limit", 6).coerceAtLeast(1),
        )

        var state = store.load()
        state = ProactiveScheduler.resetUnansweredIfReplied(state, lastUserMessageAt)
        val intentSlot = dueIntents.takeIf { it.isNotEmpty() }
            ?.joinToString(",", prefix = "intent:") { it.wakeup.id }
        val plan = if (intentSlot != null) {
            ProactivePlan(
                due = true,
                mode = ProactiveMode.FREE,
                dueAt = now,
                slot = intentSlot,
                reason = "persistent_intent_due",
                unanswered = state.unanswered,
            )
        } else if (force) {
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
            debug.append(
                ProactiveDebugEntry(
                    timestamp = now,
                    source = "worker",
                    trigger = triggerLabel,
                    mode = plan.mode?.name ?: "",
                    lastRole = lastRoleName,
                    lastUserReplied = lastUserReplied,
                    userMessageCount = userMessageCount,
                    outcome = "not_due",
                    reason = plan.reason,
                )
            )
            return false
        }
        val slot = plan.slot ?: "slot:$now"
        if (!force && state.lastRunSlot == slot) {
            store.save(state.copy(lastRunAt = now, lastRunStatus = "slot_consumed", runningLeaseUntil = 0L))
            Log.d(TAG, "Slot already handled: $slot")
            debug.append(
                ProactiveDebugEntry(
                    timestamp = now,
                    source = "worker",
                    trigger = triggerLabel,
                    mode = plan.mode?.name ?: "",
                    lastRole = lastRoleName,
                    lastUserReplied = lastUserReplied,
                    userMessageCount = userMessageCount,
                    outcome = "slot_consumed",
                    reason = "槽位已消费",
                )
            )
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

        // 情书生成可能耗时较长，普通回复可能在此期间完成，导致上面的 timed 快照过期。
        // 重读一次会话，基于最新状态决定是否生成、以及以哪条源用户消息为准。
        val freshConversation = conversation?.let { c ->
            conversationRepository.getRecentConversations(assistant.id, limit = 50)
                .firstOrNull { it.id == c.id } ?: c
        } ?: conversationRepository.getRecentConversations(assistant.id, limit = 20).maxByOrNull { it.updateAt }
        val freshSnapshotIds = freshConversation?.currentMessages.orEmpty().map { it.id.toString() }
        val freshTimed = freshConversation?.currentMessages.orEmpty()
            .mapNotNull { message ->
                if (message.role != MessageRole.USER && message.role != MessageRole.ASSISTANT) return@mapNotNull null
                val at = message.createdAt.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
                TimedMessage(message, at, message.role)
            }
            .sortedBy { it.at }
        val freshLast = freshTimed.lastOrNull()
        val freshLastIsUser = freshLast?.role == MessageRole.USER
        val sourceUserMessage = freshTimed.lastOrNull { it.role == MessageRole.USER }
        val sourceUserMessageId = sourceUserMessage?.message?.id?.toString() ?: ""
        val runState = runningState.copy(sourceUserMessageId = sourceUserMessageId)
        store.save(runState)

        when (val guard = ProactiveMessageLogic.shouldSkipBeforeGenerate(
            lastMessageIsUser = freshLastIsUser,
            hasActiveGeneration = chatService.hasActiveGeneration(),
        )) {
            is ProactiveMessageLogic.ProactiveGuard.Skip -> {
                store.save(
                    runState.copy(
                        lastRunStatus = guard.reason,
                        runningLeaseUntil = 0L,
                    )
                )
                Log.d(TAG, "Skip before generate: reason=${guard.reason}")
                debug.append(
                    ProactiveDebugEntry(
                        timestamp = now,
                        source = "worker",
                        trigger = triggerLabel,
                        mode = plan.mode?.name ?: "",
                        lastRole = freshLast?.role?.name ?: "NONE",
                        lastUserReplied = freshLast?.role == MessageRole.ASSISTANT,
                        userMessageCount = freshTimed.count { it.role == MessageRole.USER },
                        outcome = "skipped",
                        reason = guard.reason,
                    )
                )
                return false
            }
            else -> Unit
        }

        val freshLastActivityAt = maxOf(
            freshConversation?.updateAt?.toEpochMilli() ?: now,
            freshLast?.at ?: 0L,
        )
        val idleMinutes = ((now - freshLastActivityAt).coerceAtLeast(0L) / 60_000L).toInt()
        val history = freshTimed.takeLast(12)
        val maxTokens = prefs.getInt("proactive_max_tokens", 800).coerceAtLeast(16)
        // 与正常聊天保持一致：把当前助手绑定的表情包白名单一起注入，避免主动消息凭空编造表情包。
        val wakeupIntentContext = intentEngine.buildWakeupPrompt(dueIntents)
        if (wakeupIntentContext.isNotBlank()) {
            Log.d(
                TAG,
                "Injecting <persistent_intents> into proactive SYSTEM " +
                    "(due=${dueIntents.size}, ${wakeupIntentContext.length} chars)"
            )
        }
        val systemPrompt = buildSystemPrompt(assistant, maxTokens) +
            (StickerListTransformer.buildStickerListInjection(settings, assistant) ?: "") +
            if (wakeupIntentContext.isBlank()) "" else "\n\n$wakeupIntentContext"
        val silenceContext = ProactiveMessageLogic.buildSilenceContext(now, idleMinutes)
        val historyItems = history.map { item ->
            val role = when (item.role) {
                MessageRole.USER -> "user"
                MessageRole.ASSISTANT -> "assistant"
                else -> ""
            }
            val text = item.message.parts.filterIsInstance<UIMessagePart.Text>()
                .joinToString("\n") { it.text }.trim()
            ProactiveHistoryItem(role, text)
        }
        val messages = JSONArray().apply {
            ProactiveMessageLogic.buildMessages(systemPrompt, historyItems, silenceContext).forEach { msg ->
                put(JSONObject().put("role", msg.role).put("content", msg.content))
            }
        }
        val bodyJson = JSONObject()
            .put("model", modelId)
            .put("messages", messages)
            .put("max_tokens", maxTokens)
            .put("temperature", 0.9)
            .toString()

        val responseText = requestWithFallback(baseUrls, apiKey, bodyJson, models)
        if (responseText == null) {
            Log.e(TAG, "API error: all URLs unreachable")
            store.save(
                runState.copy(
                    lastRunAt = now,
                    lastRunStatus = "api_error",
                    runningLeaseUntil = 0L,
                )
            )
            debug.append(
                ProactiveDebugEntry(
                    timestamp = now,
                    source = "worker",
                    trigger = triggerLabel,
                    mode = plan.mode?.name ?: "",
                    lastRole = lastRoleName,
                    lastUserReplied = lastUserReplied,
                    userMessageCount = userMessageCount,
                    outcome = "api_error",
                    reason = "所有 URL 请求失败",
                )
            )
            return true
        }
        val replyText = extractReplyText(responseText)
        if (replyText == null || ProactiveMessageLogic.isPass(replyText)) {
            Log.d(TAG, "AI chose to skip")
            store.save(
                runState.copy(
                    lastRunStatus = "pass",
                    runningLeaseUntil = 0L,
                )
            )
            debug.append(
                ProactiveDebugEntry(
                    timestamp = now,
                    source = "worker",
                    trigger = triggerLabel,
                    mode = plan.mode?.name ?: "",
                    lastRole = lastRoleName,
                    lastUserReplied = lastUserReplied,
                    userMessageCount = userMessageCount,
                    outcome = "pass",
                    reason = "模型选择跳过（PASS）",
                )
            )
            return false
        }

        val messageId = Uuid.random()
        val aiMessage = UIMessage(
            id = messageId,
            role = MessageRole.ASSISTANT,
            parts = listOf(UIMessagePart.Text(replyText)),
        )
        val aiNode = aiMessage.toMessageNode()

        // 生成期间用户可能已发起新的生成 / 普通回复已经落库：这条主动消息已过期，直接丢弃。
        // 绝不能把节点塞进正在按 index 回写 chunk 的 messageNodes，否则会串位（旧消息顶到新消息上面）。
        fun skipAfterGenerate(reason: String): Boolean {
            store.save(runState.copy(lastRunStatus = reason, runningLeaseUntil = 0L))
            Log.d(TAG, "Skip before commit: reason=$reason")
            debug.append(
                ProactiveDebugEntry(
                    timestamp = now,
                    source = "worker",
                    trigger = triggerLabel,
                    mode = plan.mode?.name ?: "",
                    lastRole = freshLast?.role?.name ?: "NONE",
                    lastUserReplied = freshLast?.role == MessageRole.ASSISTANT,
                    userMessageCount = freshTimed.count { it.role == MessageRole.USER },
                    outcome = "skipped",
                    reason = reason,
                )
            )
            return false
        }

        val convId: Uuid
        if (conversation != null) {
            convId = conversation.id
            val latest = conversationRepository.getRecentConversations(assistant.id, limit = 50)
                .firstOrNull { it.id == conversation.id } ?: conversation
            val conversationChanged = latest.currentMessages.map { it.id.toString() } != freshSnapshotIds
            when (val guard = ProactiveMessageLogic.shouldSkipBeforeCommit(
                hasActiveGeneration = chatService.hasActiveGeneration(),
                conversationChanged = conversationChanged,
            )) {
                is ProactiveMessageLogic.ProactiveGuard.Skip -> return skipAfterGenerate(guard.reason)
                else -> Unit
            }
            val appendResult = withContext(Dispatchers.Main.immediate) {
                chatService.appendProactiveMessageIfIdle(convId, aiMessage)
            }
            when (appendResult) {
                is ProactiveAppendResult.Appended -> {
                    conversationRepository.updateConversation(appendResult.conversation)
                }
                ProactiveAppendResult.NoSession -> {
                    val updatedConv = latest.copy(
                        messageNodes = latest.messageNodes + aiNode,
                        updateAt = Instant.now(),
                    )
                    conversationRepository.updateConversation(updatedConv)
                }
                ProactiveAppendResult.Busy -> return skipAfterGenerate("generating_busy")
            }
        } else {
            when (val guard = ProactiveMessageLogic.shouldSkipBeforeCommit(
                hasActiveGeneration = chatService.hasActiveGeneration(),
                conversationChanged = false,
            )) {
                is ProactiveMessageLogic.ProactiveGuard.Skip -> return skipAfterGenerate(guard.reason)
                else -> Unit
            }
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
            text = replyText,
            createdAt = now,
            slot = slot,
        )
        store.savePending(newPending)
        val reconcileOutcome = reconcilePending(store, newPending, assistant, now)
        when (reconcileOutcome) {
            PendingOutcome.WAIT -> Log.d(TAG, "Proactive message committed, waiting for next reconciliation")
            PendingOutcome.RECONCILED -> Log.d(TAG, "Proactive message delivered: ${replyText.take(50)}")
            PendingOutcome.DROPPED -> Log.w(TAG, "Proactive message could not be reconciled")
        }
        debug.append(
            ProactiveDebugEntry(
                timestamp = now,
                source = "worker",
                trigger = triggerLabel,
                mode = plan.mode?.name ?: "",
                lastRole = lastRoleName,
                lastUserReplied = lastUserReplied,
                userMessageCount = userMessageCount,
                outcome = when (reconcileOutcome) {
                    PendingOutcome.RECONCILED -> "sent"
                    PendingOutcome.WAIT -> "pending_wait"
                    PendingOutcome.DROPPED -> "pending_dropped"
                },
                reason = when (reconcileOutcome) {
                    PendingOutcome.RECONCILED -> "已写入对话并发通知"
                    PendingOutcome.WAIT -> "等待下次对账"
                    PendingOutcome.DROPPED -> "未能对账，已丢弃"
                },
            )
        )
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

    /**
     * 主动消息只用助手原本的 systemPrompt（人格/规则原样不动）和可选的情书数据，
     * 不再拼接「## 主动消息」这类单独的提示词；时间与沉默事实由 buildSilenceContext 提供。
     * maxTokens 来自设置页的 Max Tokens：作为本轮篇幅额度告诉模型（见 buildLengthBudget）。
     */
    private fun buildSystemPrompt(assistant: Assistant, maxTokens: Int): String {
        return buildString {
            if (assistant.systemPrompt.isNotBlank()) {
                appendLine(assistant.systemPrompt)
                appendLine()
            }
            getTodayLoveLetter()?.let { letter ->
                appendLine("<today_love_letter>今日の情書：$letter</today_love_letter>")
                appendLine()
            }
            appendLine(ProactiveMessageLogic.buildLengthBudget(maxTokens))
        }.trimEnd()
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
