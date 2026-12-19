package me.rerere.rikkahub.ui.components.ai

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.rikkahub.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val CollapsedWidth = 58.dp
private val CollapsedHeight = 86.dp
private val ExpandedWidth = 132.dp
private val ExpandedHeight = 164.dp

private enum class PetKind(
    val key: String,
    val label: String,
    val openRes: Int,
    val closedRes: Int,
) {
    KK("kk", "KK", R.drawable.pet_kk_open, R.drawable.pet_kk_closed),
    LUOKA("luoka", "洛卡", R.drawable.pet_luoka_open, R.drawable.pet_luoka_closed);

    companion object {
        fun fromKey(key: String): PetKind = values().firstOrNull { it.key == key } ?: KK
    }
}

/**
 * 输入框上沿的桌宠（KK 棕兔 / 洛卡粉兔）。
 *
 * 收起时躲在输入框背后、只探出头，由输入框毛玻璃把身子糊掉；点一下展开成完整全身，
 * 脱离输入框站在聊天区底部，可以走路、被点击（poked 跳跃 + 爱心）、被拎起来拖拽摇晃
 * 和松手下落着地（参考小手机桌宠的 idle/walk/poked/held/shake/fall 动作，不做台词）。
 * 展开时顶部会出现切换 KK / 洛卡 和收起的小工具条。
 */
@Composable
fun InputPet(
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    hazeState: HazeState? = null,
    petType: String = PetKind.KK.key,
    onPetTypeChange: (String) -> Unit = {},
) {
    val kind = PetKind.fromKey(petType)
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var expanded by remember { mutableStateOf(false) }
    var petX by remember { mutableFloatStateOf(Float.NaN) }
    var lift by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var walking by remember { mutableStateOf(false) }
    var facingRight by remember { mutableStateOf(true) }
    var dragRotation by remember { mutableFloatStateOf(0f) }

    val blink = remember { Animatable(0f) }
    val poke = remember { Animatable(0f) }
    val landing = remember { Animatable(0f) }

    val breath = rememberInfiniteTransition(label = "input_pet_breath").animateFloat(
        initialValue = 1f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "input_pet_breath_scale",
    )
    val stepPhase = rememberInfiniteTransition(label = "input_pet_step").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 320, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "input_pet_step_phase",
    )

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2800, 5200))
            blink.animateTo(1f, tween(durationMillis = 70))
            delay(100)
            blink.animateTo(0f, tween(durationMillis = 90))
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val topBound = with(density) { topInset.toPx() } + with(density) { 8.dp.toPx() }
        val inputTop = maxH - with(density) { bottomInset.toPx() }
        val margin = with(density) { 12.dp.toPx() }
        val collapsedW = with(density) { CollapsedWidth.toPx() }
        val collapsedH = with(density) { CollapsedHeight.toPx() }
        val expandedW = with(density) { ExpandedWidth.toPx() }
        val expandedH = with(density) { ExpandedHeight.toPx() }
        val collapsedX = maxW - with(density) { 18.dp.toPx() } - collapsedW
        val collapsedY = maxH - with(density) { bottomInset.toPx() } + with(density) { 20.dp.toPx() } - collapsedH
        val groundY = (inputTop - with(density) { 8.dp.toPx() } - expandedH).coerceAtLeast(topBound)
        val minX = margin
        val maxX = (maxW - margin - expandedW).coerceAtLeast(minX)
        val maxLift = (groundY - topBound - with(density) { 58.dp.toPx() }).coerceAtLeast(0f)

        LaunchedEffect(expanded) {
            if (expanded) {
                if (petX.isNaN()) petX = maxX
                petX = petX.coerceIn(minX, maxX)
                lift = lift.coerceIn(0f, maxLift)
            } else {
                dragging = false
                walking = false
                lift = 0f
                dragRotation = 0f
            }
        }

        LaunchedEffect(minX, maxX, maxLift) {
            if (!petX.isNaN()) petX = petX.coerceIn(minX, maxX)
            lift = lift.coerceIn(0f, maxLift)
        }

        // 展开后在地面附近随机来回走两步
        LaunchedEffect(expanded, minX, maxX) {
            if (!expanded) return@LaunchedEffect
            while (isActive) {
                delay(Random.nextLong(2200, 5200))
                val startX = petX
                if (dragging || walking || lift > 0f || startX.isNaN() || maxX - minX < with(density) { 32.dp.toPx() }) {
                    continue
                }
                val minDistance = with(density) { 36.dp.toPx() }
                var targetX = startX
                if (maxX - minX <= minDistance * 2f) {
                    targetX = if (startX < (minX + maxX) / 2f) maxX else minX
                } else {
                    repeat(4) {
                        val candidate = Random.nextFloat() * (maxX - minX) + minX
                        if (abs(candidate - startX) >= minDistance) targetX = candidate
                    }
                }
                if (abs(targetX - startX) < with(density) { 8.dp.toPx() }) continue
                facingRight = targetX > startX
                walking = true
                val distanceDp = with(density) { abs(targetX - startX).toDp().value }
                val durationMs = ((distanceDp / 58f) * 1000f).toLong().coerceIn(700L, 2600L)
                val startTime = withFrameNanos { it }
                var done = false
                while (isActive && !done) {
                    withFrameNanos { now ->
                        val t = ((now - startTime) / 1_000_000f / durationMs).coerceIn(0f, 1f)
                        val eased = t * t * (3f - 2f * t)
                        if (!dragging && expanded) {
                            petX = startX + (targetX - startX) * eased
                        }
                        if (t >= 1f || dragging) done = true
                    }
                }
                walking = false
            }
        }

        // 松手后从悬空处落到地面并压扁回弹
        LaunchedEffect(dragging, expanded) {
            if (!expanded || dragging || lift <= 0f) return@LaunchedEffect
            var velocity = 0f
            var lastFrame = 0L
            val gravity = with(density) { 3600.dp.toPx() }
            while (lift > 0f) {
                withFrameNanos { now ->
                    if (lastFrame == 0L) lastFrame = now
                    val dt = ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.032f)
                    lastFrame = now
                    velocity += gravity * dt
                    lift = (lift - velocity * dt).coerceAtLeast(0f)
                }
            }
            landing.snapTo(1f)
            landing.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow))
        }

        // 拖拽结束后的倾斜回正
        LaunchedEffect(dragging) {
            if (!dragging) {
                while (abs(dragRotation) > 0.15f) {
                    dragRotation *= 0.82f
                    withFrameNanos { }
                }
                dragRotation = 0f
            }
        }

        val isPoked = poke.value > 0f && poke.value < 1f
        val pokeSin = if (isPoked) sin(poke.value * PI).toFloat() else 0f
        val hopPx = pokeSin * with(density) { 7.dp.toPx() }
        val pokeTilt = if (isPoked) sin(poke.value * PI * 3).toFloat() * 7f else 0f
        val forcedClosed = (isPoked && poke.value in 0.12f..0.58f) ||
            (dragging && abs(dragRotation) > 4f)
        val eyesAlpha = maxOf(blink.value, if (forcedClosed) 1f else 0f)
        val step = if (walking) sin(stepPhase.value * 2f * PI).toFloat() else 0f
        val landingValue = landing.value
        val baseScaleX = breath.value * (if (isPoked) 1f + 0.06f * pokeSin else 1f + 0.05f * landingValue)
        val baseScaleY = breath.value * (if (isPoked) 1f - 0.06f * pokeSin else 1f - 0.07f * landingValue)
        val rotation = pokeTilt + dragRotation + step * 4f
        val bobPx = -abs(step) * with(density) { 2.5.dp.toPx() }
        val renderX = if (expanded) {
            if (petX.isNaN()) maxX else petX
        } else {
            collapsedX
        }
        val petY = (if (expanded) groundY - lift else collapsedY) - hopPx + bobPx
        val facingScale = if (expanded && !facingRight) -1f else 1f
        val petHazeModifier = if (hazeState != null) {
            Modifier.hazeSource(state = hazeState, zIndex = 2f)
        } else {
            Modifier
        }
        val interactionSource = remember { MutableInteractionSource() }

        Box(
            modifier = Modifier
                .offset { IntOffset(renderX.roundToInt(), petY.roundToInt()) }
                .size(
                    width = if (expanded) ExpandedWidth else CollapsedWidth,
                    height = if (expanded) ExpandedHeight else CollapsedHeight,
                )
                .then(petHazeModifier)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = facingScale * baseScaleX
                        scaleY = baseScaleY
                        rotationZ = rotation
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                        if (!expanded) {
                            petX = maxX
                            lift = 0f
                            expanded = true
                        } else {
                            scope.launch {
                                poke.snapTo(0f)
                                poke.animateTo(1f, tween(durationMillis = 620, easing = LinearEasing))
                            }
                        }
                    }
                    .pointerInput(expanded, minX, maxX, maxLift) {
                        if (!expanded) return@pointerInput
                        detectDragGestures(
                            onDragStart = {
                                dragging = true
                                dragRotation = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val startX = if (petX.isNaN()) maxX else petX
                                petX = (startX + dragAmount.x).coerceIn(minX, maxX)
                                lift = (lift - dragAmount.y).coerceIn(0f, maxLift)
                                val dxDp = with(density) { dragAmount.x.toDp().value }
                                dragRotation = (dragRotation * 0.65f + dxDp * 4.5f).coerceIn(-14f, 14f)
                            },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        )
                    }
            ) {
                Image(
                    painter = painterResource(kind.openRes),
                    contentDescription = if (expanded) "小宠物，点击互动，拖动换位置" else "展开小宠物",
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomCenter,
                    modifier = Modifier.fillMaxSize(),
                )
                Image(
                    painter = painterResource(kind.closedRes),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = eyesAlpha },
                )
            }

            if (expanded && isPoked) {
                val heartsAlpha = (1f - poke.value).coerceIn(0f, 1f)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset { IntOffset(0, (-20.dp.toPx() * poke.value).roundToInt()) }
                        .graphicsLayer { alpha = heartsAlpha },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_heart),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = Color(0xFFFF86A6),
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_heart),
                        contentDescription = null,
                        modifier = Modifier
                            .size(10.dp)
                            .offset(y = 5.dp),
                        tint = Color(0xFFFFA6BD),
                    )
                }
            }
        }

        if (expanded) {
            val controlWidth = with(density) { 104.dp.toPx() }
            val controlHeight = with(density) { 34.dp.toPx() }
            val petTop = groundY - lift - hopPx
            val controlY = (petTop - controlHeight - with(density) { 4.dp.toPx() }).coerceAtLeast(topBound)
            val controlX = renderX.coerceIn(
                with(density) { 8.dp.toPx() },
                (maxW - with(density) { 8.dp.toPx() } - controlWidth).coerceAtLeast(with(density) { 8.dp.toPx() }),
            )
            Surface(
                modifier = Modifier
                    .offset { IntOffset(controlX.roundToInt(), controlY.roundToInt()) }
                    .height(34.dp),
                shape = RoundedCornerShape(17.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                shadowElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    PetSelectButton(kind = PetKind.KK, selected = kind == PetKind.KK) {
                        haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                        onPetTypeChange(PetKind.KK.key)
                    }
                    PetSelectButton(kind = PetKind.LUOKA, selected = kind == PetKind.LUOKA) {
                        haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                        onPetTypeChange(PetKind.LUOKA.key)
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                                expanded = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = HugeIcons.Cancel01,
                            contentDescription = "收起桌宠",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PetSelectButton(
    kind: PetKind,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )
            .then(
                if (selected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                else Modifier
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(kind.openRes),
            contentDescription = "切换到${kind.label}",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(24.dp),
        )
    }
}
