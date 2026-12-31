package me.rerere.rikkahub.ui.context

import androidx.compose.runtime.staticCompositionLocalOf
import com.dokar.sonner.ToastType
import com.dokar.sonner.ToasterState
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration

val LocalToaster = staticCompositionLocalOf<ToasterState> { error("Not provided") }

private val dailyFaces = listOf(
    "( 𓂂 '꒳' ))`꒳' 𓂂)",
    "ᔦ ° ꒳ ° ᔨ ̖́-",
    "₊⁺♡\u200C₊⁺",
    "(//'ω'//)",
    "(*´ω`*)",
)

private val warningFaces = listOf(
    "｡ﾟ(ﾟ´ω`ﾟ)ﾟ｡",
    "(´;ω;`)",
    "Σ(ﾟДﾟ)",
    "(；д；)",
)

private val toastFaceCounter = AtomicInteger()

/**
 * 轻量 UI 提示统一从这里走：仅在展示层给提示句尾加上会轮换的颜文字。
 * 不动正文、历史记录、提示词或日志。
 */
fun ToasterState.showMood(
    message: String,
    type: ToastType = ToastType.Normal,
    duration: Duration? = null,
) {
    val text = message.withUiMood(type == ToastType.Error || type == ToastType.Warning)
    if (duration != null) {
        show(message = text, type = type, duration = duration)
    } else {
        show(message = text, type = type)
    }
}

/**
 * Snackbar、确认弹窗等也复用同一套轮换，避免只改到了 Toast。
 * warning=true 用警示/失败组，其余用日常组。
 */
fun String.withUiMood(warning: Boolean = false): String {
    val base = trimEnd().trimEnd('。').trimEnd()
    if (base.isBlank()) return this
    val faces = if (warning) warningFaces else dailyFaces
    if (faces.any { endsWith(it) }) return this
    val face = faces[Math.floorMod(toastFaceCounter.getAndIncrement(), faces.size)]
    return "$base $face"
}
