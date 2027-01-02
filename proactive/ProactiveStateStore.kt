package me.rerere.rikkahub.data.service

import android.content.Context
import org.json.JSONObject

data class ProactivePending(
    val messageId: String,
    val conversationId: String,
    val assistantId: String,
    val assistantName: String,
    val text: String,
    val createdAt: Long,
    val slot: String,
)

class ProactiveStateStore(context: Context) {
    private val prefs = context.getSharedPreferences("proactive_prefs", Context.MODE_PRIVATE)

    fun load(): ProactiveState = ProactiveState(
        lastWakeAt = prefs.getLong("state_last_wake", 0L),
        lastContactAt = prefs.getLong("state_last_contact", 0L),
        unanswered = prefs.getInt("state_unanswered", 0),
        ackAt = prefs.getLong("state_ack", 0L),
        lastRunSlot = prefs.getString("state_run_slot", "") ?: "",
        lastRunAt = prefs.getLong("state_run_at", 0L),
        lastRunStatus = prefs.getString("state_run_status", "") ?: "",
        runningLeaseUntil = prefs.getLong("state_lease_until", 0L),
        lastDeliveredMessageId = prefs.getString("state_last_delivered", "") ?: "",
        dailyDay = prefs.getString("state_daily_day", "") ?: "",
        dailyDelivered = prefs.getInt("state_daily_delivered", 0),
        sourceUserMessageId = prefs.getString("state_source_user", "") ?: "",
        handledUserMessageId = prefs.getString("state_handled_user", "") ?: "",
        handledUserMessageAt = prefs.getLong("state_handled_at", 0L),
    )

    fun save(state: ProactiveState) {
        prefs.edit()
            .putLong("state_last_wake", state.lastWakeAt)
            .putLong("state_last_contact", state.lastContactAt)
            .putInt("state_unanswered", state.unanswered)
            .putLong("state_ack", state.ackAt)
            .putString("state_run_slot", state.lastRunSlot)
            .putLong("state_run_at", state.lastRunAt)
            .putString("state_run_status", state.lastRunStatus)
            .putLong("state_lease_until", state.runningLeaseUntil)
            .putString("state_last_delivered", state.lastDeliveredMessageId)
            .putString("state_daily_day", state.dailyDay)
            .putInt("state_daily_delivered", state.dailyDelivered)
            .putString("state_source_user", state.sourceUserMessageId)
            .putString("state_handled_user", state.handledUserMessageId)
            .putLong("state_handled_at", state.handledUserMessageAt)
            .commit()
    }

    /** 普通回复成功后，把最后一条用户消息标记为「已处理」，并清掉上一轮的源标记。 */
    fun markUserMessageHandled(userMessageId: String, at: Long) {
        if (userMessageId.isBlank()) return
        val state = load()
        save(
            state.copy(
                handledUserMessageId = userMessageId,
                handledUserMessageAt = at,
                sourceUserMessageId = "",
            )
        )
    }

    /** 该用户消息是否已被普通回复处理过（即其后已存在普通 assistant 回复）。 */
    fun isUserMessageHandled(userMessageId: String): Boolean {
        if (userMessageId.isBlank()) return false
        return load().handledUserMessageId == userMessageId
    }

    fun loadPending(): ProactivePending? {
        val raw = prefs.getString("state_pending", null) ?: return null
        return try {
            val obj = JSONObject(raw)
            ProactivePending(
                messageId = obj.getString("messageId"),
                conversationId = obj.getString("conversationId"),
                assistantId = obj.optString("assistantId"),
                assistantName = obj.optString("assistantName"),
                text = obj.getString("text"),
                createdAt = obj.optLong("createdAt", 0L),
                slot = obj.optString("slot"),
            )
        } catch (e: Exception) {
            prefs.edit().remove("state_pending").commit()
            null
        }
    }

    fun savePending(pending: ProactivePending) {
        val obj = JSONObject()
            .put("messageId", pending.messageId)
            .put("conversationId", pending.conversationId)
            .put("assistantId", pending.assistantId)
            .put("assistantName", pending.assistantName)
            .put("text", pending.text)
            .put("createdAt", pending.createdAt)
            .put("slot", pending.slot)
        prefs.edit().putString("state_pending", obj.toString()).commit()
    }

    fun clearPending() {
        prefs.edit().remove("state_pending").commit()
    }

    fun markEnabled(now: Long) {
        val current = load()
        save(
            current.copy(
                lastWakeAt = now,
                lastContactAt = 0L,
                unanswered = 0,
                lastRunStatus = "",
                runningLeaseUntil = 0L,
            )
        )
    }
}
