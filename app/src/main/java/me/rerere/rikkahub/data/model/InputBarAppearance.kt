package me.rerere.rikkahub.data.model

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.serialization.Serializable

/** 聊天底栏预览/调色时可选中的部件。 */
enum class InputBarPart {
    SURFACE, CAT, STAR, BULB, PLUS, SEND
}

@Serializable
data class InputBarButtonColors(
    /** 圆形底（小圆点）的颜色，ARGB hex。 */
    val circleColor: Long = 0xFFF4AFC6,
    /** 圆钮里图标的颜色，ARGB hex。 */
    val iconColor: Long = 0xFF61273C,
)

@Serializable
data class InputBarColors(
    /** 在线聊天底栏外层的底色。 */
    val surfaceColor: Long = 0xFFFFE4EE,
    val cat: InputBarButtonColors = InputBarButtonColors(),
    val star: InputBarButtonColors = InputBarButtonColors(),
    val bulb: InputBarButtonColors = InputBarButtonColors(),
    val plus: InputBarButtonColors = InputBarButtonColors(),
    /** null 表示发送按钮继续跟随主题色，只有用户改过颜色后才固定。 */
    val send: InputBarButtonColors? = null,
) {
    companion object {
        val LIGHT_DEFAULT = InputBarColors()
        val DARK_DEFAULT = InputBarColors(
            surfaceColor = 0xFF3B2730,
            cat = InputBarButtonColors(circleColor = 0xFF7A4056, iconColor = 0xFFFFD5E2),
            star = InputBarButtonColors(circleColor = 0xFF7A4056, iconColor = 0xFFFFD5E2),
            bulb = InputBarButtonColors(circleColor = 0xFF7A4056, iconColor = 0xFFFFD5E2),
            plus = InputBarButtonColors(circleColor = 0xFF7A4056, iconColor = 0xFFFFD5E2),
        )

        fun defaults(darkTheme: Boolean): InputBarColors = if (darkTheme) DARK_DEFAULT else LIGHT_DEFAULT
    }
}

/** 用户自定义的聊天底栏配色；浅色、深色分开保存，未改过的那一套沿用默认粉色。 */
@Serializable
data class InputBarAppearance(
    val light: InputBarColors? = null,
    val dark: InputBarColors? = null,
) {
    fun colorsFor(darkTheme: Boolean): InputBarColors =
        (if (darkTheme) dark else light) ?: InputBarColors.defaults(darkTheme)

    fun withColors(darkTheme: Boolean, colors: InputBarColors): InputBarAppearance =
        if (darkTheme) copy(dark = colors) else copy(light = colors)
}

fun InputBarColors.buttonColors(part: InputBarPart): InputBarButtonColors? = when (part) {
    InputBarPart.CAT -> cat
    InputBarPart.STAR -> star
    InputBarPart.BULB -> bulb
    InputBarPart.PLUS -> plus
    InputBarPart.SEND -> send
    InputBarPart.SURFACE -> null
}

fun InputBarColors.withButtonColors(part: InputBarPart, colors: InputBarButtonColors): InputBarColors = when (part) {
    InputBarPart.CAT -> copy(cat = colors)
    InputBarPart.STAR -> copy(star = colors)
    InputBarPart.BULB -> copy(bulb = colors)
    InputBarPart.PLUS -> copy(plus = colors)
    InputBarPart.SEND -> copy(send = colors)
    InputBarPart.SURFACE -> this
}

/** Compose 颜色转成与配置字段一致的 ARGB Long。 */
fun Color.toInputBarColorLong(): Long = toArgb().toLong() and 0xFFFFFFFFL
