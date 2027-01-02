package me.rerere.rikkahub.ui.theme.presets

import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.theme.PresetTheme

/**
 * 「01 粉」主题：照着洛卡自己做的那套 01 页面取色（#FCE5EB 底 / #F1C5D4 边 / #A36779 字）。
 * 浅色是最像她想要的那种软粉；深色是同一套色的暗版，留给线下大长文窗口用。
 */
val Pink01ThemePreset by lazy {
    PresetTheme(
        id = "pink01",
        name = { Text(stringResource(id = R.string.theme_name_pink01)) },
        standardLight = pink01LightScheme,
        standardDark = pink01DarkScheme,
    )
}

private val pink01LightScheme = lightColorScheme(
    primary = Color(0xFFA36779),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFCE5EB),
    onPrimaryContainer = Color(0xFF5C2E3C),
    secondary = Color(0xFFC98A9E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFBE6EE),
    onSecondaryContainer = Color(0xFF6B3D4C),
    tertiary = Color(0xFFD9A08B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFDE8DF),
    onTertiaryContainer = Color(0xFF6B4034),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFFFF7FA),
    onBackground = Color(0xFF3E2A31),
    surface = Color(0xFFFFFCFD),
    onSurface = Color(0xFF3E2A31),
    surfaceVariant = Color(0xFFFBE6EE),
    onSurfaceVariant = Color(0xFF7A5A64),
    outline = Color(0xFFF1C5D4),
    outlineVariant = Color(0xFFF7DCE4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF9FB),
    surfaceContainer = Color(0xFFFFF4F8),
    surfaceContainerHigh = Color(0xFFFDEDF2),
    surfaceContainerHighest = Color(0xFFFBE6EE),
)

private val pink01DarkScheme = darkColorScheme(
    primary = Color(0xFFF3B8C8),
    onPrimary = Color(0xFF5A2733),
    primaryContainer = Color(0xFF7A3D4C),
    onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = Color(0xFFD8ABB8),
    onSecondary = Color(0xFF3F252C),
    secondaryContainer = Color(0xFF573A42),
    onSecondaryContainer = Color(0xFFF6DCE3),
    tertiary = Color(0xFFE5C0AC),
    onTertiary = Color(0xFF432B22),
    tertiaryContainer = Color(0xFF5D4137),
    onTertiaryContainer = Color(0xFFFFDBCB),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1A1216),
    onBackground = Color(0xFFF0DEE3),
    surface = Color(0xFF1F161A),
    onSurface = Color(0xFFF0DEE3),
    surfaceVariant = Color(0xFF4A343B),
    onSurfaceVariant = Color(0xFFD5BBC4),
    outline = Color(0xFF9C7A85),
    outlineVariant = Color(0xFF4A343B),
    surfaceContainerLowest = Color(0xFF140E11),
    surfaceContainerLow = Color(0xFF211A1E),
    surfaceContainer = Color(0xFF261E22),
    surfaceContainerHigh = Color(0xFF312830),
    surfaceContainerHighest = Color(0xFF3C323A),
)
