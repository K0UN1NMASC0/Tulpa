package me.rerere.rikkahub.ui.pages.chat

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.service.OfflineWeather
import me.rerere.rikkahub.ui.components.ai.TablerIcons
import me.rerere.rikkahub.ui.hooks.rememberAmoledDarkMode
import me.rerere.rikkahub.ui.theme.LocalExtendColors
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.ui.theme.darkExtendColors
import me.rerere.rikkahub.ui.theme.findPresetTheme
import me.rerere.rikkahub.ui.theme.findThemeById
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** 线下见面页是否正在展示：聊天组件据此切换成暗色的沉浸式气泡。 */
val LocalOfflineChat = staticCompositionLocalOf { false }

/** 把线下见面页的组件树切到当前主题的暗色版本（不污染线上界面）。 */
@Composable
fun OfflineMeetTheme(
    setting: Settings,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val amoledDarkMode by rememberAmoledDarkMode()
    val colorScheme = remember(
        setting.themeId,
        setting.customThemes,
        setting.dynamicColor,
        amoledDarkMode,
    ) {
        val darkScheme = when {
            setting.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                dynamicDarkColorScheme(context)
            else -> {
                val theme = findThemeById(setting.themeId, setting.customThemes)
                    ?: findPresetTheme(setting.themeId)
                theme.getColorScheme(dark = true)
            }
        }
        if (amoledDarkMode) {
            darkScheme.copy(background = Color(0xFF000000), surface = Color(0xFF000000))
        } else {
            darkScheme
        }
    }
    val extendColors = remember { darkExtendColors() }
    CompositionLocalProvider(
        LocalDarkMode provides true,
        LocalExtendColors provides extendColors,
        LocalOfflineChat provides true,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}

/**
 * 线下见面页的布景：当前主题暗色渐变、可选的独立背景图、星点与雪 / 雨粒子。
 */
@Composable
fun OfflineModeBackground(
    assistant: Assistant?,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val weather = OfflineWeather.fromRaw(assistant?.offlineWeather)
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxSize()
            .hazeSource(state = hazeState, zIndex = 0f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colors.background,
                            colors.surfaceContainerLow,
                            colors.surfaceContainer,
                            colors.surface,
                        )
                    )
                )
        )

        val ambient = assistant?.offlineBackground
        val ambientOpacity = assistant?.offlineBackgroundOpacity ?: 1f
        if (!ambient.isNullOrBlank()) {
            AsyncImage(
                model = ambient,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(ambientOpacity.coerceIn(0f, 1f)),
            )
        } else {
            OfflineAmbientGlow()
        }
        if (!ambient.isNullOrBlank()) {
            OfflineAmbientGlow(dim = 0.55f)
        }
        OfflineStars()
        OfflineWeatherLayer(weather = weather, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun OfflineAmbientGlow(dim: Float = 1f) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primary.copy(alpha = 0.26f * dim),
                    primary.copy(alpha = 0f),
                ),
                center = Offset(size.width * 0.82f, size.height * 0.12f),
                radius = size.width * 0.72f,
            ),
            center = Offset(size.width * 0.82f, size.height * 0.12f),
            radius = size.width * 0.72f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    tertiary.copy(alpha = 0.18f * dim),
                    tertiary.copy(alpha = 0f),
                ),
                center = Offset(size.width * 0.08f, size.height * 0.72f),
                radius = size.width * 0.85f,
            ),
            center = Offset(size.width * 0.08f, size.height * 0.72f),
            radius = size.width * 0.85f,
        )
    }
}

@Composable
private fun OfflineStars() {
    val dots = remember {
        val random = Random(29)
        List(38) {
            Triple(random.nextFloat(), random.nextFloat(), random.nextFloat())
        }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        dots.forEach { (x, y, a) ->
            if (y < 0.58f) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.12f + a * 0.30f),
                    radius = (0.6f + a * 1.1f).dp.toPx(),
                    center = Offset(x * size.width, y * size.height),
                )
            }
        }
    }
}

private data class WeatherParticle(
    val x: Float,
    val y: Float,
    val size: Float,
    val speed: Float,
    val alpha: Float,
    val sway: Float,
    val phase: Float,
)

@Composable
private fun OfflineWeatherLayer(weather: OfflineWeather, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "offlineWeather")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "offlineWeatherProgress",
    )
    val particles = remember(weather) {
        val random = Random(if (weather == OfflineWeather.Snow) 1221 else 1222)
        val count = if (weather == OfflineWeather.Snow) 54 else 58
        List(count) {
            if (weather == OfflineWeather.Snow) {
                WeatherParticle(
                    x = random.nextFloat(),
                    y = random.nextFloat(),
                    size = 1.1f + random.nextFloat() * 2.4f,
                    speed = 0.32f + random.nextFloat() * 0.65f,
                    alpha = 0.25f + random.nextFloat() * 0.55f,
                    sway = 0.008f + random.nextFloat() * 0.03f,
                    phase = random.nextFloat() * 2f * PI.toFloat(),
                )
            } else {
                WeatherParticle(
                    x = random.nextFloat(),
                    y = random.nextFloat(),
                    size = 12f + random.nextFloat() * 18f,
                    speed = 0.85f + random.nextFloat() * 0.85f,
                    alpha = 0.10f + random.nextFloat() * 0.28f,
                    sway = 0f,
                    phase = 0f,
                )
            }
        }
    }
    Canvas(modifier = modifier) {
        particles.forEach { particle ->
            val y = ((particle.y + progress * particle.speed) % 1f) * size.height
            if (weather == OfflineWeather.Snow) {
                val wave = sin((progress * 2f * PI.toFloat()) + particle.phase)
                val rawX = particle.x + wave * particle.sway
                val x = ((rawX % 1f) + 1f) % 1f * size.width
                drawCircle(
                    color = Color.White.copy(alpha = particle.alpha),
                    radius = particle.size.dp.toPx(),
                    center = Offset(x, y),
                )
            } else {
                val slope = 3.2f.dp.toPx()
                val x = particle.x * size.width - y * 0.045f
                drawLine(
                    color = Color(0xFFB7CEFF).copy(alpha = particle.alpha),
                    start = Offset(x, y),
                    end = Offset(x - slope, y + particle.size.dp.toPx()),
                    strokeWidth = 1.25f.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
fun OfflineModeHeader(
    assistant: Assistant,
    onWeatherChange: (OfflineWeather) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val weather = OfflineWeather.fromRaw(assistant.offlineWeather)
    var weatherMenuExpanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = colors.primary.copy(alpha = 0.20f),
                contentColor = colors.onPrimaryContainer,
                shape = RoundedCornerShape(50),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = TablerIcons.Heart,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "卧室",
                        fontSize = 12.sp,
                        letterSpacing = 0.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Box {
                Surface(
                    onClick = { weatherMenuExpanded = true },
                    color = colors.surface.copy(alpha = 0.55f),
                    contentColor = colors.onSurface,
                    shape = RoundedCornerShape(50),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OfflineWeatherGlyph(weather)
                        Spacer(Modifier.width(4.dp))
                        Text(weather.label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("  ▾", fontSize = 11.sp, color = colors.onSurfaceVariant)
                    }
                }
                DropdownMenu(
                    expanded = weatherMenuExpanded,
                    onDismissRequest = { weatherMenuExpanded = false },
                    containerColor = colors.surfaceContainerHigh,
                ) {
                    OfflineWeather.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    OfflineWeatherGlyph(option)
                                    Spacer(Modifier.width(8.dp))
                                    Text(option.label)
                                }
                            },
                            onClick = {
                                weatherMenuExpanded = false
                                onWeatherChange(option)
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                onClick = onExit,
                color = colors.primary.copy(alpha = 0.20f),
                contentColor = colors.onPrimaryContainer,
                shape = RoundedCornerShape(50),
            ) {
                Text(
                    text = "回到线上",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun OfflineWeatherGlyph(weather: OfflineWeather) {
    when (weather) {
        OfflineWeather.Snow -> Icon(
            imageVector = TablerIcons.Snowflake,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
        )
        OfflineWeather.Rain -> Text("☂", fontSize = 13.sp)
    }
}

/** 进入线下页面时把系统栏图标切成浅色（适配暗色背景），退出时还原。 */
@Composable
fun OfflineSystemBarsEffect(isOffline: Boolean, wasDark: Boolean) {
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(isOffline) {
        val window = context.findActivity()?.window
        if (isOffline && window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
        onDispose {
            if (isOffline && window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !wasDark
                controller.isAppearanceLightNavigationBars = !wasDark
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
