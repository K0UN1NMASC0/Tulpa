package me.rerere.rikkahub.data.service

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 主动消息的调试记录（环形缓冲，最多 60 条）。
 * 只记录触发/角色/结局等元信息，绝不记录聊天正文。
 */
data class ProactiveDebugEntry(
    val timestamp: Long,
    val source: String,
    val trigger: String,
    val mode: String,
    val lastRole: String,
    val lastUserReplied: Boolean,
    val userMessageCount: Int,
    val outcome: String,
    val reason: String,
)

class ProactiveDebugStore(context: Context) {
    private val prefs = context.getSharedPreferences("proactive_debug", Context.MODE_PRIVATE)

    fun append(entry: ProactiveDebugEntry) {
        val list = load().toMutableList()
        list.add(0, entry)
        val arr = JSONArray()
        for (e in list.take(MAX_ENTRIES)) {
            arr.put(
                JSONObject()
                    .put("timestamp", e.timestamp)
                    .put("source", e.source)
                    .put("trigger", e.trigger)
                    .put("mode", e.mode)
                    .put("lastRole", e.lastRole)
                    .put("lastUserReplied", e.lastUserReplied)
                    .put("userMessageCount", e.userMessageCount)
                    .put("outcome", e.outcome)
                    .put("reason", e.reason),
            )
        }
        prefs.edit().putString("entries", arr.toString()).commit()
    }

    fun load(): List<ProactiveDebugEntry> {
        val raw = prefs.getString("entries", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        ProactiveDebugEntry(
                            timestamp = obj.optLong("timestamp", 0L),
                            source = obj.optString("source"),
                            trigger = obj.optString("trigger"),
                            mode = obj.optString("mode"),
                            lastRole = obj.optString("lastRole"),
                            lastUserReplied = obj.optBoolean("lastUserReplied", false),
                            userMessageCount = obj.optInt("userMessageCount", 0),
                            outcome = obj.optString("outcome"),
                            reason = obj.optString("reason"),
                        ),
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun clear() {
        prefs.edit().remove("entries").commit()
    }

    companion object {
        private const val MAX_ENTRIES = 60
    }
}
