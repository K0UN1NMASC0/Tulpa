package me.rerere.rikkahub.ui.components.ai

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.rerere.rikkahub.R
import kotlin.random.Random

/**
 * 输入框上沿探头的小宠物（KK 棕兔）。
 *
 * 默认露出整张脸和头肩，脚踩在输入框上沿，不占布局高度；点一下展开看全只，再点一下收起。
 * 睁眼帧常驻、闭眼帧叠加淡入淡出眨眼（避免交叉淡入透出底色），呼吸缩放从底部起，点按时轻轻弹一下。
 */
@Composable
fun InputPet(
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    var eyesClosed by remember { mutableStateOf(false) }
    var bounceCount by remember { mutableStateOf(0) }

    val width by animateDpAsState(
        targetValue = if (expanded) 132.dp else 58.dp,
        animationSpec = tween(durationMillis = 220),
        label = "input_pet_width",
    )
    val height by animateDpAsState(
        targetValue = if (expanded) 164.dp else 68.dp,
        animationSpec = tween(durationMillis = 220),
        label = "input_pet_height",
    )

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2800, 5200))
            eyesClosed = true
            delay(120)
            eyesClosed = false
        }
    }

    val breath = rememberInfiniteTransition(label = "input_pet_breath").animateFloat(
        initialValue = 1f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "input_pet_breath_scale",
    )
    val blinkAlpha by animateFloatAsState(
        targetValue = if (eyesClosed) 1f else 0f,
        animationSpec = tween(durationMillis = 70),
        label = "input_pet_blink",
    )

    val bounce = remember { Animatable(1f) }
    LaunchedEffect(bounceCount) {
        if (bounceCount > 0) {
            bounce.snapTo(1f)
            bounce.animateTo(1.12f, tween(durationMillis = 90))
            bounce.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.38f,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
    }

    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .graphicsLayer {
                val scale = breath.value * bounce.value
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                bounceCount++
                expanded = !expanded
            }
    ) {
        Image(
            painter = painterResource(R.drawable.pet_kk_open),
            contentDescription = if (expanded) "收起小宠物" else "展开小宠物",
            contentScale = if (expanded) ContentScale.Fit else ContentScale.Crop,
            alignment = if (expanded) Alignment.BottomCenter else Alignment.TopCenter,
            modifier = Modifier.fillMaxSize(),
        )
        Image(
            painter = painterResource(R.drawable.pet_kk_closed),
            contentDescription = null,
            contentScale = if (expanded) ContentScale.Fit else ContentScale.Crop,
            alignment = if (expanded) Alignment.BottomCenter else Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = blinkAlpha },
        )
    }
}
