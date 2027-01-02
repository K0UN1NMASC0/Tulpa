package me.rerere.rikkahub.ui.components.message

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/** 一次长按回弹只指向一个气泡：key 是气泡编号，nonce 区分同一气泡的多次长按。 */
data class BubbleBounce(val key: Int, val nonce: Int)

/**
 * 气泡被长按时的果冻回弹，只缩放调用它的那**一个**气泡。
 *
 * 之前旧实现把缩放放在整条消息的 Column 上，一次回复分成多个气泡时会一起跳；
 * 现在每个气泡各有一颗独立的 Animatable，外层只负责告诉我们是哪一颗被按了。
 * 同时把气泡在窗口里的位置回报给外层，用来按长按坐标命中具体气泡。
 */
@Composable
fun BubbleJelly(
    bubbleKey: Int,
    bounce: BubbleBounce?,
    onBoundsChanged: (Int, Rect) -> Unit,
    onDisposed: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scale = remember { Animatable(1f) }

    DisposableEffect(bubbleKey) {
        onDispose { onDisposed(bubbleKey) }
    }

    LaunchedEffect(bounce?.nonce) {
        if (bounce?.key == bubbleKey) {
            scale.snapTo(1f)
            scale.animateTo(0.965f, tween(durationMillis = 70))
            scale.animateTo(
                1f,
                spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
            )
        } else if (scale.value != 1f) {
            // 上一次回弹还没结束就按了别的气泡：停掉这次的残留缩放
            scale.snapTo(1f)
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                onBoundsChanged(bubbleKey, coordinates.boundsInRoot())
            }
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
    ) {
        content()
    }
}
