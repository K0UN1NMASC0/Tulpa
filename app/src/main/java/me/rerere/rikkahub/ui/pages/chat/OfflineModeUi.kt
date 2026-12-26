package me.rerere.rikkahub.ui.pages.chat

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.service.OfflineWeather
import me.rerere.rikkahub.ui.theme.LocalExtendColors
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.ui.theme.darkExtendColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** 线下见面页是否正在展示：聊天组件据此切换成暗色的沉浸式气泡。 */
val LocalOfflineChat = staticCompositionLocalOf { false }

/** 线下见面的独立配色：暮色紫 + 玫瑰粉，不跟线上亮色主题走。 */
val OfflineMeetColorScheme = darkColorScheme(
    primary = Color(0xFFFFB1D3),
    onPrimary = Color(0xFF53203A),
    primaryContainer = Color(0xFF54243D),
    onPrimaryContainer = Color(0xFFFFD9E7),
    inversePrimary = Color(0xFF8D4F6C),
    secondary = Color(0xFFE3B8FF),
    onSecondary = Color(0xFF3E2453),
    secondaryContainer = Color(0xFF3A2748),
    onSecondaryContainer = Color(0xFFF2DDFF),
    tertiary = Color(0xFFFFD29D),
    onTertiary = Color(0xFF482A05),
    tertiaryContainer = Color(0xFF49311A),
    onTertiaryContainer = Color(0xFFFFE2BF),
    background = Color(0xFF110D19),
    onBackground = Color(0xFFF8EEF5),
    surface = Color(0xFF150F1E),
    onSurface = Color(0xFFF8EEF5),
    surfaceVariant = Color(0xFF30263C),
    onSurfaceVariant = Color(0xFFD3C5DC),
    surfaceTint = Color(0xFFFFB1D3),
    inverseSurface = Color(0xFFF8EEF5),
    inverseOnSurface = Color(0xFF312A38),
    outline = Color(0xFF9A8DA5),
    outlineVariant = Color(0xFF4A3F56),
    surfaceBright = Color(0xFF30263C),
    surfaceDim = Color(0xFF150F1E),
    surfaceContainerLowest = Color(0xFF0C0812),
    surfaceContainerLow = Color(0xFF1A1323),
    surfaceContainer = Color(0xFF20172B),
    surfaceContainerHigh = Color(0xFF2B2037),
    surfaceContainerHighest = Color(0xFF372A43),
)

/** 把线下见面页的组件树切到独立的暮色暗色主题（不污染线上界面）。 */
@Composable
fun OfflineMeetTheme(content: @Composable () -> Unit) {
    val extendColors = remember { darkExtendColors() }
    CompositionLocalProvider(
        LocalDarkMode provides true,
        LocalExtendColors provides extendColors,
        LocalOfflineChat provides true,
    ) {
        MaterialTheme(
            colorScheme = OfflineMeetColorScheme,
            content = content,
        )
    }
}

object OfflineChatPalette {
    val userBubble = Color(0xFF61354D)
    val aiBubble = Color(0xFF2C2238)
    val userText = Color(0xFFFFF0F6)
    val aiText = Color(0xFFFFF3F7)
    val border = Color(0xAA8E6881)
}

/**
 * 线下见面页的布景：暮色渐变、可选的独立背景图、月光与雪 / 雨粒子。
 */
@Composable
fun OfflineModeBackground(
    assistant: Assistant?,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val weather = OfflineWeather.fromRaw(assistant?.offlineWeather)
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
                            Color(0xFF100C1B),
                            Color(0xFF21152B),
                            Color(0xFF302039),
                            Color(0xFF2B1A30),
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
        // 统一压暗，保证夜色氛围和气泡/输入框的对比度。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xA60B0713),
                            Color(0x5C0B0713),
                            Color(0x990B0713),
                        )
                    )
                )
        )
        if (!ambient.isNullOrBlank()) {
            OfflineAmbientGlow(dim = 0.55f)
        }
        OfflineMoon()
        OfflineWeatherLayer(weather = weather, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun OfflineAmbientGlow(dim: Float = 1f) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFE78AB6).copy(alpha = 0.26f * dim),
                    Color(0x00E78AB6),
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
                    Color(0xFF7D82E8).copy(alpha = 0.18f * dim),
                    Color(0x007D82E8),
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
private fun OfflineMoon() {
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
        val center = Offset(size.width * 0.84f, size.height * 0.105f)
        val radius = 24.dp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFE7C2).copy(alpha = 0.30f),
                    Color(0x00FFE7C2),
                ),
                center = center,
                radius = radius * 4.2f,
            ),
            center = center,
            radius = radius * 4.2f,
        )
        drawCircle(
            color = Color(0xFFFFF1D6).copy(alpha = 0.72f),
            radius = radius,
            center = center,
        )
        drawCircle(
            color = Color(0xFF1C1228).copy(alpha = 0.88f),
            radius = radius * 0.88f,
            center = Offset(center.x + radius * 0.45f, center.y - radius * 0.22f),
        )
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
    val today = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = Color(0x26FFB1D3),
                contentColor = Color(0xFFFFE4EF),
                shape = RoundedCornerShape(50),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFFA5CB))
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "线下见面中",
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
                    color = Color(0x24FFFFFF),
                    contentColor = Color(0xFFF8EEF5),
                    shape = RoundedCornerShape(50),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(weather.symbol, fontSize = 13.sp)
                        Spacer(Modifier.width(4.dp))
                        Text(weather.label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("  ▾", fontSize = 11.sp, color = Color(0xFFCDBFD7))
                    }
                }
                DropdownMenu(
                    expanded = weatherMenuExpanded,
                    onDismissRequest = { weatherMenuExpanded = false },
                    containerColor = Color(0xFF2D2138),
                ) {
                    OfflineWeather.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text("${option.symbol}  ${option.label}") },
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
                color = Color(0x36FFFFFF),
                contentColor = Color(0xFFFFF0F7),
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
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OfflineMeetAvatar(assistant = assistant)
            Spacer(Modifier.width(13.dp))
            Column {
                Text(
                    text = "${assistant.name.ifBlank { "KK" }} · 就在身边",
                    fontFamily = FontFamily.Serif,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFFFF3F8),
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "$today · 今天这一页，只写我们",
                    fontSize = 12.sp,
                    color = Color(0xFFD9CADF),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private val OfflineWeather.symbol: String
    get() = when (this) {
        OfflineWeather.Snow -> "❄"
        OfflineWeather.Rain -> "☂"
    }

@Composable
private fun OfflineMeetAvatar(assistant: Assistant) {
    Surface(
        modifier = Modifier.size(60.dp),
        shape = CircleShape,
        color = Color(0xFF3B243C),
        border = BorderStroke(1.5.dp, Color(0x77FFE4F0)),
        tonalElevation = 0.dp,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (val avatar = assistant.avatar) {
                is Avatar.Image -> AsyncImage(
                    model = avatar.url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                is Avatar.Emoji -> Text(
                    text = avatar.content,
                    fontSize = 30.sp,
                    textAlign = TextAlign.Center,
                )
                Avatar.Dummy -> Text(
                    text = assistant.name.ifBlank { "K" }.take(1),
                    fontSize = 25.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFFFE8F1),
                )
            }
        }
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
