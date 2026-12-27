package me.rerere.rikkahub.ui.pages.favorite

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 对话收藏专属的浅色雾粉配色，不跟随外层的深色主题。 */
internal object FavoriteLook {
    val PaperTop = Color(0xFFFFFAFA)
    val PaperMid = Color(0xFFFCF2F5)
    val PaperBottom = Color(0xFFF6E8ED)
    val Card = Color(0xFFFFFCFB)
    val CardTint = Color(0xFFFCF5F6)
    val Ink = Color(0xFF44343B)
    val InkSoft = Color(0xFF6F5C64)
    val InkFaint = Color(0xFF96818A)
    val Accent = Color(0xFF996173)
    val AccentDeep = Color(0xFF7A4B5C)
    val AccentSoft = Color(0xFFF2E1E7)
    val AccentWash = Color(0xFFFBF2F5)
    val Border = Color(0xFFEBD9DF)
    val Hairline = Color(0xFFE6D3DA)
    val RoseHaze = Color(0xFFF1D8E1)
    val WindowTagBackground = Color(0xFFF5E9ED)
    val ScrimText = Color(0xFF8B7680)

    val Serif = FontFamily.Serif
    val Mono = FontFamily.Monospace
    val Sans = FontFamily.SansSerif

    val scheme = lightColorScheme(
        primary = Accent,
        onPrimary = Color.White,
        primaryContainer = AccentSoft,
        onPrimaryContainer = AccentDeep,
        secondary = Color(0xFFAA8390),
        onSecondary = Color.White,
        secondaryContainer = AccentSoft,
        onSecondaryContainer = Ink,
        tertiary = Color(0xFFA5847A),
        onTertiary = Color.White,
        background = PaperTop,
        onBackground = Ink,
        surface = Card,
        onSurface = Ink,
        surfaceVariant = AccentWash,
        onSurfaceVariant = InkSoft,
        surfaceContainerLowest = Color(0xFFFFFCFB),
        surfaceContainerLow = Color(0xFFFFF8F9),
        surfaceContainer = Color(0xFFFFF6F8),
        surfaceContainerHigh = Color(0xFFFBF0F3),
        surfaceContainerHighest = Color(0xFFF7E9EE),
        outline = Border,
        outlineVariant = Hairline,
        error = Color(0xFF9A4F5C),
        onError = Color.White,
        inverseSurface = Ink,
        inverseOnSurface = PaperTop,
        inversePrimary = AccentSoft,
        surfaceTint = Accent,
    )
}

@Composable
internal fun FavoriteTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = FavoriteLook.scheme, content = content)
}

@Composable
internal fun FavoriteRoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(FavoriteLook.Card.copy(alpha = 0.86f))
            .border(BorderStroke(0.8.dp, FavoriteLook.Border), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = FavoriteLook.InkSoft,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** 很淡的奶白粉底 + 雾玫瑰色光晕，像一页被日光晒暖的纸。 */
internal fun Modifier.favoritePaperBackground(): Modifier = drawBehind {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(FavoriteLook.PaperTop, FavoriteLook.PaperMid, FavoriteLook.PaperBottom),
            startY = 0f,
            endY = size.height,
        )
    )
    drawCircle(
        color = FavoriteLook.RoseHaze.copy(alpha = 0.55f),
        radius = size.width * 0.70f,
        center = Offset(size.width * 1.02f, -size.height * 0.015f),
    )
    drawCircle(
        color = FavoriteLook.RoseHaze.copy(alpha = 0.30f),
        radius = size.width * 0.62f,
        center = Offset(-size.width * 0.08f, size.height * 0.90f),
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.35f), Color.Transparent),
            center = Offset(size.width * 0.26f, size.height * 0.30f),
            radius = size.width * 0.55f,
        )
    )
}
