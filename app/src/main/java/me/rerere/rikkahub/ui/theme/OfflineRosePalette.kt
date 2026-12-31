package me.rerere.rikkahub.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * 线下见面页专属的「暗夜玫瑰雾粉」配色。
 *
 * 只在 [me.rerere.rikkahub.ui.pages.chat.OfflineMeetTheme] 内使用，不影响线上主题、
 * 自定义气泡颜色或其他页面的配色。深色底偏酒红玫瑰，不采用偏棕灰/中性灰的暗色。
 */
object OfflineRosePalette {
    // ---- 夜色底图 ----
    val BackTop = Color(0xFF21121D)
    val BackMid = Color(0xFF2A1723)
    val BackLow = Color(0xFF321B2A)
    val BackBottom = Color(0xFF261520)
    val GlowWarm = Color(0xFFCC7D99)
    val GlowSoft = Color(0xFF7D3352)
    val Star = Color(0xFFF7E4EE)
    val Snow = Color(0xFFFBEFF5)
    val Rain = Color(0xFFD8AEC7)

    val BackgroundBrush: Brush = Brush.verticalGradient(
        listOf(BackTop, BackMid, BackLow, BackBottom)
    )

    // ---- 对白气泡：TA 与「我」各自独立 ----
    val UserBubble = Color(0xB8301E2C)
    val UserBorder = Color(0x47F0B2C8)
    val UserText = Color(0xFFF7E6EE)
    val AiBubble = Color(0xB8743852)
    val AiBorder = Color(0x61FFC6DA)
    val AiText = Color(0xFFFFF0F5)
    val MetaText = Color(0xA6EBCADA)
    val TranslationText = Color(0xFFD8B8C8)
    val BubbleDivider = Color(0x29F0B2C8)
    val VoiceButtonFill = Color(0xFFF4D9E3)
    val VoiceButtonIcon = Color(0xFF8C4561)
    val VoiceAction = Color(0xFFDDAFC2)
    val VoiceFavorite = Color(0xFFFFD0DF)

    // ---- 旁白/叙述（非对白）：更轻，不抢对白 ----
    val NarrationFill = Color(0x61261824)
    val NarrationBar = Color(0x52F0B2C8)
    val NarrationText = Color(0xFFC9ABC0)

    // ---- 顶部三枚胶囊按钮 ----
    val TopScrimTop = Color(0x73180E18)
    val TopScrimEnd = Color(0x00180E18)
    val GlassFill = Color(0x8F2A1A26)
    val GlassBorder = Color(0x3DF5BCD0)
    val ExitFill = Color(0x732A1A26)
    val GlassText = Color(0xFFF2D8E3)
    val GlassIcon = Color(0xFFF0C6D7)
    val GlassIconMuted = Color(0xFFDDAFC2)

    // ---- 底部输入区 ----
    val InputScrimStart = Color(0x00160C16)
    val InputScrimMid = Color(0x40160C16)
    val InputScrimEnd = Color(0xD9160C16)
    val InputFill = Color(0xD12C1B29)
    val InputBorder = Color(0x42F0B2C8)
    val InputText = Color(0xFFFFF0F5)
    val Placeholder = Color(0x7AE8C4D4)
    val ActionFill = Color(0xD13A2133)
    val ActionBorder = Color(0x40F0B2C8)
    val ActionIcon = Color(0xFFF0C6D7)
    val SendFill = Color(0xFFD989AB)
    val SendContent = Color(0xFF2B1320)
    val Accent = Color(0xFFEAB5CA)
    val AccentSoft = Color(0xFFB67A95)

    val InputScrim: Brush = Brush.verticalGradient(
        0f to InputScrimStart,
        0.45f to InputScrimMid,
        1f to InputScrimEnd,
    )

    val ColorScheme = darkColorScheme(
        primary = Color(0xFFEAB7CD),
        onPrimary = Color(0xFF432133),
        primaryContainer = Color(0xFF5B2B42),
        onPrimaryContainer = Color(0xFFFFE4EF),
        inversePrimary = Color(0xFF8B465F),
        secondary = Color(0xFFD6A5BD),
        onSecondary = Color(0xFF402235),
        secondaryContainer = Color(0xFF4B2B3F),
        onSecondaryContainer = Color(0xFFF7DCE8),
        tertiary = Color(0xFFE7BCC8),
        onTertiary = Color(0xFF452733),
        tertiaryContainer = Color(0xFF57303D),
        onTertiaryContainer = Color(0xFFFFDDE6),
        background = BackMid,
        onBackground = Color(0xFFF7E3EC),
        surface = Color(0xFF2B1725),
        onSurface = Color(0xFFF7E3EC),
        surfaceVariant = Color(0xFF3A2233),
        onSurfaceVariant = Color(0xFFDDBCCB),
        surfaceTint = Color(0xFFEAB7CD),
        inverseSurface = Color(0xFFF5DDE7),
        inverseOnSurface = Color(0xFF39212F),
        outline = Color(0xFFB58A9D),
        outlineVariant = Color(0xFF684456),
        scrim = Color(0xFF120910),
        surfaceBright = Color(0xFF432639),
        surfaceDim = Color(0xFF1D1019),
        surfaceContainerLowest = Color(0xFF190E17),
        surfaceContainerLow = Color(0xFF241420),
        surfaceContainer = Color(0xFF2A1725),
        surfaceContainerHigh = Color(0xFF342030),
        surfaceContainerHighest = Color(0xFF3D2536),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        primaryFixed = Color(0xFFFFD8E7),
        onPrimaryFixed = Color(0xFF3A1123),
        primaryFixedDim = Color(0xFFE9B6CD),
        onPrimaryFixedVariant = Color(0xFF643249),
        secondaryFixed = Color(0xFFFBD9E8),
        onSecondaryFixed = Color(0xFF321522),
        secondaryFixedDim = Color(0xFFDDB9CB),
        onSecondaryFixedVariant = Color(0xFF533246),
        tertiaryFixed = Color(0xFFFFD8E4),
        onTertiaryFixed = Color(0xFF3F1726),
        tertiaryFixedDim = Color(0xFFE7BBC8),
        onTertiaryFixedVariant = Color(0xFF5C3040),
    )
}
