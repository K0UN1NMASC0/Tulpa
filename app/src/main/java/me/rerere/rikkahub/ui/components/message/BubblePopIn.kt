package me.rerere.rikkahub.ui.components.message

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 气泡「一个一个跳出来」的入场动画。
 *
 * 只做视觉：放大 + 上浮 + 淡入，spring 带一点点回弹（不会把气泡弹歪，只是收尾时轻轻弹一下）。
 * 流式生成时同一段文字反复重组不会重播，因为每个 [index] 的动画状态是 remember 住的；
 * 只有新冒出来的那一条（新的 index）才会播放。
 *
 * @param index 该气泡在这一条消息里的序号，用来做错峰（0 号立刻出来，后面的依次跟上）
 * @param animate 要不要播。历史消息滚回来时不播，避免每次滚动都在跳
 */
@Composable
fun BubblePopIn(
    index: Int,
    animate: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    val rise = with(LocalDensity.current) { 10.dp.toPx() }

    LaunchedEffect(animate) {
        if (animate && progress.value < 1f) {
            // 错峰：0 号立刻，之后的每一格多等 70ms，最多等 350ms
            if (index > 0) delay(index.coerceAtMost(5) * 70L)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.62f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            val scale = 0.90f + 0.10f * p
            scaleX = scale
            scaleY = scale
            translationY = (1f - p) * rise
            transformOrigin = TransformOrigin(0.5f, 0.5f)
        }
    ) {
        content()
    }
}
