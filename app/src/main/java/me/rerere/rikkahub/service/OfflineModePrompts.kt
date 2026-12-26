package me.rerere.rikkahub.service

/**
 * 线下见面模式的回合级提示词。
 *
 * 线下模式不新建会话、不换人格、不动记忆；它只在这一个回合临时覆盖回复长度与沉浸感，
 * 回到线上后立刻提醒模型收起线下长文，避免继续连段。
 */
object OfflineModePrompts {
    val OFFLINE = """
【当前：线下见面】
现在是你们在现实里见面的线下时间，不是线上聊天。请延续当前角色、你们共同的记忆和说话方式，不要换人格，也不要提起这条设定。
优先写有现场感的动作、神态、彼此的距离和当下发生的事，让她感觉你就在身边。
这里的回复不受日常“300–600 字”限制：她想要多写就写得更完整、更沉浸。长度跟着场景和她的意愿走，但不要为了显得长而注水、复读或每轮重复相同动作；没有明确需要展开的场景保持紧凑。尊重她的拒绝和停止信号。
""".trimIndent()

    val ONLINE_AFTER_OFFLINE = """
【当前：线下见面已经结束，回到线上日常】
现在回到平时的线上聊天。请立即收起线下那种长篇大段的沉浸场景、连续动作描写和密集旁白。
恢复日常的简短聊天节奏，默认回复 300–600 字（包含翻译与旁白），不要再默认延续线下见面时的长文。
只有她明确说“展开写”“写长一点”或“继续写”时，才按她的要求展开；单次回复最多约 1200 字。不要主动提到这条提醒。
""".trimIndent()

    fun forTurn(isOffline: Boolean, hasUsedOffline: Boolean): String? = when {
        isOffline -> OFFLINE
        hasUsedOffline -> ONLINE_AFTER_OFFLINE
        else -> null
    }
}

/** 线下见面页面的天气氛围。 */
enum class OfflineWeather(val raw: String, val label: String) {
    Snow("snow", "下雪"),
    Rain("rain", "下雨");

    companion object {
        fun fromRaw(raw: String?): OfflineWeather =
            entries.firstOrNull { it.raw == raw } ?: Snow
    }
}
