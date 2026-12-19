package me.rerere.rikkahub.ui.components.ai

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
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
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val CollapsedHeight = 86.dp
private val ExpandedHeight = 164.dp
private val CollapsedGroupGap = 2.dp
private val ExpandedPairGap = 8.dp

private enum class PetKind(
    val openRes: Int,
    val closedRes: Int,
    val aspectRatio: Float,
) {
    KK(R.drawable.pet_kk_open, R.drawable.pet_kk_closed, 573f / 845f),
    LUOKA(R.drawable.pet_luoka_open, R.drawable.pet_luoka_closed, 540f / 883f),
}

/**
 * 输入框上沿的桌宠（KK 棕兔和洛卡粉兔一起出现）。
 *
 * 两只兔子各自是独立图层、各自移动和互动，不共享位置与动画。
 * 收起时躲在输入框背后、只探出头，由输入框毛玻璃把身子糊掉；点任意一只展开成完整全身，
 * 脱离输入框、停在输入框上方一点的位置，可以各自走路、被戳（跳跃 + 爱心）、
 * 被单独拎起来拖拽摇晃和松手下落着地。
 */
@Composable
fun InputPet(
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    hazeState: HazeState? = null,
    onDraggingChange: (Boolean) -> Unit = {},
) {
    val density = LocalDensity.current
    val currentOnDraggingChange by rememberUpdatedState(onDraggingChange)
    var expanded by remember { mutableStateOf(false) }
    var draggingKind by remember { mutableStateOf<PetKind?>(null) }
    var draggedCenterX by remember { mutableFloatStateOf(Float.NaN) }

    LaunchedEffect(draggingKind) {
        currentOnDraggingChange(draggingKind != null)
    }
    DisposableEffect(Unit) {
        onDispose { currentOnDraggingChange(false) }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val topBound = with(density) { topInset.toPx() } + with(density) { 8.dp.toPx() }
        val inputTop = maxH - with(density) { bottomInset.toPx() }
        val margin = with(density) { 12.dp.toPx() }
        val collapsedH = with(density) { CollapsedHeight.toPx() }
        val expandedH = with(density) { ExpandedHeight.toPx() }
        val collapsedY = inputTop + with(density) { 20.dp.toPx() } - collapsedH
        // 展开后停在输入框上方，留出一点距离，不贴在输入框上
        val groundGap = with(density) { 18.dp.toPx() }
        val groundY = (inputTop - groundGap - expandedH).coerceAtLeast(topBound)

        val kinds = PetKind.values()
        val collapsedWidths = kinds.map { collapsedH * it.aspectRatio }
        val expandedWidths = kinds.map { expandedH * it.aspectRatio }
        val collapsedGap = with(density) { CollapsedGroupGap.toPx() }
        val expandedGap = with(density) { ExpandedPairGap.toPx() }
        val collapsedTotalWidth = collapsedWidths.sum() + collapsedGap * (kinds.size - 1)
        val expandedTotalWidth = expandedWidths.sum() + expandedGap * (kinds.size - 1)
        val collapsedStartX = maxW - with(density) { 18.dp.toPx() } - collapsedTotalWidth
        val expandedStartX = ((maxW - expandedTotalWidth) / 2f).coerceAtLeast(margin)

        var collapsedCursor = collapsedStartX
        var expandedCursor = expandedStartX
        kinds.forEachIndexed { index, kind ->
            val collapsedX = collapsedCursor
            collapsedCursor += collapsedWidths[index] + collapsedGap
            val initialX = expandedCursor
            expandedCursor += expandedWidths[index] + expandedGap
            PetActor(
                kind = kind,
                expanded = expanded,
                collapsedX = collapsedX,
                collapsedY = collapsedY,
                initialX = initialX,
                groundY = groundY,
                topBound = topBound,
                margin = margin,
                maxW = maxW,
                density = density,
                hazeState = hazeState,
                isOtherDragged = draggingKind != null && draggingKind != kind,
                otherCenterX = draggedCenterX,
                onExpandRequest = { expanded = true },
                onDraggingChange = { dragging ->
                    if (dragging) {
                        draggingKind = kind
                    } else {
                        if (draggingKind == kind) {
                            draggingKind = null
                            draggedCenterX = Float.NaN
                        }
                    }
                },
                onDraggedCenterChange = { draggedCenterX = it },
            )
        }

        if (expanded) {
            val closeSize = with(density) { 28.dp.toPx() }
            val closeX = (maxW - with(density) { 20.dp.toPx() } - closeSize).coerceAtLeast(
                with(density) { 8.dp.toPx() },
            )
            val closeY = (groundY - with(density) { 10.dp.toPx() }).coerceAtLeast(topBound)
            Surface(
                modifier = Modifier
                    .offset { IntOffset(closeX.roundToInt(), closeY.roundToInt()) }
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        expanded = false
                    },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                shadowElevation = 1.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = HugeIcons.Cancel01,
                        contentDescription = "收起桌宠",
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PetActor(
    kind: PetKind,
    expanded: Boolean,
    collapsedX: Float,
    collapsedY: Float,
    initialX: Float,
    groundY: Float,
    topBound: Float,
    margin: Float,
    maxW: Float,
    density: Density,
    hazeState: HazeState?,
    isOtherDragged: Boolean,
    otherCenterX: Float,
    onExpandRequest: () -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onDraggedCenterChange: (Float) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnDraggingChange by rememberUpdatedState(onDraggingChange)
    val currentOnDraggedCenterChange by rememberUpdatedState(onDraggedCenterChange)
    val currentOtherCenterX by rememberUpdatedState(otherCenterX)

    var petX by remember { mutableFloatStateOf(Float.NaN) }
    var lift by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var walking by remember { mutableStateOf(false) }
    var dragRotation by remember { mutableFloatStateOf(0f) }
    var dragTargetX by remember { mutableFloatStateOf(0f) }
    var dragTargetLift by remember { mutableFloatStateOf(0f) }
    var reactionHop by remember { mutableFloatStateOf(0f) }
    val petCoordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    var dragLastRoot by remember { mutableStateOf<Offset?>(null) }

    val blink = remember { Animatable(0f) }
    val poke = remember { Animatable(0f) }
    val landing = remember { Animatable(0f) }

    val breath = rememberInfiniteTransition(label = "input_pet_breath_${kind.name}").animateFloat(
        initialValue = 1f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "input_pet_breath_scale",
    )
    val stepPhase = rememberInfiniteTransition(label = "input_pet_step_${kind.name}").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 320, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "input_pet_step_phase",
    )

    val collapsedWidth = CollapsedHeight * kind.aspectRatio
    val expandedWidth = ExpandedHeight * kind.aspectRatio
    val expandedWidthPx = with(density) { expandedWidth.toPx() }
    val maxX = (maxW - margin - expandedWidthPx).coerceAtLeast(margin)

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2800, 5200))
            blink.animateTo(1f, tween(durationMillis = 70))
            delay(100)
            blink.animateTo(0f, tween(durationMillis = 90))
        }
    }

    DisposableEffect(Unit) {
        onDispose { currentOnDraggingChange(false) }
    }

    LaunchedEffect(expanded) {
        if (expanded) {
            if (petX.isNaN()) petX = initialX.coerceIn(margin, maxX)
            petX = petX.coerceIn(margin, maxX)
            lift = lift.coerceIn(0f, maxLiftOf(groundY, topBound, density))
        } else {
            if (dragging) currentOnDraggingChange(false)
            dragging = false
            walking = false
            lift = 0f
            dragRotation = 0f
        }
    }

    LaunchedEffect(margin, maxX, groundY, topBound) {
        if (!petX.isNaN()) petX = petX.coerceIn(margin, maxX)
        lift = lift.coerceIn(0f, maxLiftOf(groundY, topBound, density))
    }

    // 展开后各自独立地在地面附近随机走动
    LaunchedEffect(expanded, margin, maxX, isOtherDragged) {
        if (!expanded || isOtherDragged) return@LaunchedEffect
        while (isActive) {
            delay(Random.nextLong(2600, 6200))
            val startX = petX
            if (dragging || walking || lift > 0f || isOtherDragged || startX.isNaN() || maxX - margin < with(density) { 32.dp.toPx() }) {
                continue
            }
            val minDistance = with(density) { 36.dp.toPx() }
            var targetX = startX
            if (maxX - margin <= minDistance * 2f) {
                targetX = if (startX < (margin + maxX) / 2f) maxX else margin
            } else {
                repeat(4) {
                    val candidate = Random.nextFloat() * (maxX - margin) + margin
                    if (abs(candidate - startX) >= minDistance) targetX = candidate
                }
            }
            if (abs(targetX - startX) < with(density) { 8.dp.toPx() }) continue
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

    // 被拎的兔子会一跳一跳地追向另一只，同时配合生气/哭哭表情
    LaunchedEffect(expanded, isOtherDragged) {
        if (!expanded || !isOtherDragged) {
            reactionHop = 0f
            return@LaunchedEffect
        }
        while (isActive) {
            val targetCenter = currentOtherCenterX
            val startX = if (petX.isNaN()) initialX.coerceIn(margin, maxX) else petX
            val dx = targetCenter - (startX + expandedWidthPx / 2f)
            if (!targetCenter.isNaN() && !dragging) {
                val direction = if (dx >= 0f) 1f else -1f
                val maxStep = with(density) { (if (kind == PetKind.KK) 26.dp else 20.dp).toPx() }
                val step = if (abs(dx) > with(density) { 4.dp.toPx() }) {
                    minOf(abs(dx) * 0.4f, maxStep)
                } else {
                    0f
                }
                val endX = (startX + direction * step).coerceIn(margin, maxX)
                val durationNanos = if (kind == PetKind.KK) 380_000_000L else 420_000_000L
                val startTime = withFrameNanos { it }
                var done = false
                while (isActive && !done) {
                    withFrameNanos { now ->
                        val t = ((now - startTime).toFloat() / durationNanos).coerceIn(0f, 1f)
                        reactionHop = sin(t * PI).toFloat()
                        val eased = t * t * (3f - 2f * t)
                        if (!dragging && expanded) petX = startX + (endX - startX) * eased
                        if (t >= 1f) done = true
                    }
                }
            }
            reactionHop = 0f
            delay(100)
        }
    }

    // 拎起来时用弹簧阻尼跟随手指（有重量拖拽感），松手后从悬空处落到地面并压扁回弹
    LaunchedEffect(dragging, expanded) {
        if (!expanded) return@LaunchedEffect
        val maxLift = maxLiftOf(groundY, topBound, density)
        if (dragging) {
            var velocityX = 0f
            var velocityLift = 0f
            var lastFrame = 0L
            var elapsed = 0f
            while (isActive && dragging) {
                withFrameNanos { now ->
                    if (lastFrame == 0L) lastFrame = now
                    val dt = ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.032f)
                    lastFrame = now
                    elapsed += dt
                    val startX = if (petX.isNaN()) initialX.coerceIn(margin, maxX) else petX
                    val stiffness = 85f
                    val damping = 14f
                    velocityX += ((dragTargetX - startX) * stiffness - velocityX * damping) * dt
                    velocityLift += ((dragTargetLift - lift) * stiffness - velocityLift * damping) * dt
                    petX = (startX + velocityX * dt).coerceIn(margin, maxX)
                    lift = (lift + velocityLift * dt).coerceIn(0f, maxLift)
                    val sway = sin(elapsed * 4.5f) * 2.0f
                    dragRotation = (velocityX * 0.02f + sway).coerceIn(-16f, 16f)
                    currentOnDraggedCenterChange(petX + expandedWidthPx / 2f)
                }
            }
            dragRotation = 0f
        } else if (lift > 0f) {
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
        if (petX.isNaN()) initialX.coerceIn(margin, maxX) else petX
    } else {
        collapsedX
    }
    val reactionOffset = reactionHop * with(density) {
        (if (kind == PetKind.KK) 14.dp else 10.dp).toPx()
    }
    val petY = (if (expanded) groundY - lift else collapsedY) - hopPx + bobPx - reactionOffset
    val reactionAlpha by animateFloatAsState(
        targetValue = if (expanded && isOtherDragged) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "pet_reaction_alpha",
    )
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
                width = if (expanded) expandedWidth else collapsedWidth,
                height = if (expanded) ExpandedHeight else CollapsedHeight,
            )
            .then(petHazeModifier)
            .onGloballyPositioned { petCoordinates.value = it }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                if (!expanded) {
                    onExpandRequest()
                } else {
                    scope.launch {
                        poke.snapTo(0f)
                        poke.animateTo(1f, tween(durationMillis = 620, easing = LinearEasing))
                    }
                }
            }
            // 手势层放在缩放/旋转层外面，避免拖动时坐标跟着旋转反馈而跑偏
            .pointerInput(expanded, margin, maxX, groundY, topBound) {
                if (!expanded) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        dragRotation = 0f
                        walking = false
                        val startX = if (petX.isNaN()) initialX.coerceIn(margin, maxX) else petX
                        dragTargetX = startX
                        dragTargetLift = lift
                        dragLastRoot = petCoordinates.value?.localToRoot(offset) ?: offset
                        currentOnDraggingChange(true)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val root = petCoordinates.value?.localToRoot(change.position) ?: change.position
                        val lastRoot = dragLastRoot ?: root
                        dragLastRoot = root
                        val dragAmount = root - lastRoot
                        dragTargetX = (dragTargetX + dragAmount.x).coerceIn(margin, maxX)
                        dragTargetLift = (dragTargetLift - dragAmount.y).coerceIn(
                            0f,
                            maxLiftOf(groundY, topBound, density),
                        )
                    },
                    onDragEnd = {
                        dragging = false
                        dragLastRoot = null
                        currentOnDraggingChange(false)
                    },
                    onDragCancel = {
                        dragging = false
                        dragLastRoot = null
                        currentOnDraggingChange(false)
                    },
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = baseScaleX
                    scaleY = baseScaleY
                    rotationZ = rotation
                    transformOrigin = TransformOrigin(0.5f, 1f)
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
            if (expanded && reactionAlpha > 0.01f) {
                PetReactionFace(
                    kind = kind,
                    alpha = reactionAlpha,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (expanded && isPoked) {
            val heartsAlpha = (1f - poke.value).coerceIn(0f, 1f)
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, (-24.dp.toPx() * poke.value).roundToInt()) }
                    .graphicsLayer { alpha = heartsAlpha },
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_heart_filled),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = Color(0xFFFFB8CA),
                )
                Icon(
                    painter = painterResource(R.drawable.ic_heart_filled),
                    contentDescription = null,
                    modifier = Modifier
                        .size(15.dp)
                        .offset(y = 6.dp),
                    tint = Color(0xFFFFCDD8),
                )
            }
        }
    }
}

private fun maxLiftOf(groundY: Float, topBound: Float, density: Density): Float {
    return (groundY - topBound - with(density) { 58.dp.toPx() }).coerceAtLeast(0f)
}

@Composable
private fun PetReactionFace(
    kind: PetKind,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 3.4.dp.toPx()
        val browColor = if (kind == PetKind.KK) Color(0xFF6B4A42) else Color(0xFF8A5A66)
        if (kind == PetKind.KK) {
            // 凶凶的八字眉 + 额头青筋
            drawLine(
                color = browColor,
                start = Offset(0.21f * w, 0.49f * h),
                end = Offset(0.34f * w, 0.555f * h),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
                alpha = alpha,
            )
            drawLine(
                color = browColor,
                start = Offset(0.79f * w, 0.49f * h),
                end = Offset(0.66f * w, 0.555f * h),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
                alpha = alpha,
            )
            val markColor = Color(0xFFE87A7A)
            val cx = 0.83f * w
            val cy = 0.36f * h
            val radius = 8.dp.toPx()
            for (i in 0 until 4) {
                val angle = (PI / 4.0 + i * PI / 2.0).toFloat()
                drawLine(
                    color = markColor,
                    start = Offset(cx + cos(angle) * radius * 0.45f, cy + sin(angle) * radius * 0.45f),
                    end = Offset(cx + cos(angle) * radius, cy + sin(angle) * radius),
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    alpha = alpha,
                )
            }
        } else {
            // 难过的眉毛和眼泪
            drawLine(
                color = browColor,
                start = Offset(0.22f * w, 0.565f * h),
                end = Offset(0.335f * w, 0.505f * h),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
                alpha = alpha,
            )
            drawLine(
                color = browColor,
                start = Offset(0.78f * w, 0.565f * h),
                end = Offset(0.665f * w, 0.505f * h),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
                alpha = alpha,
            )
            val tearColor = Color(0xFF9ED8FF)
            drawOval(
                color = tearColor,
                topLeft = Offset(0.265f * w, 0.655f * h),
                size = Size(0.055f * w, 0.095f * h),
                alpha = alpha,
            )
            drawOval(
                color = tearColor,
                topLeft = Offset(0.68f * w, 0.655f * h),
                size = Size(0.055f * w, 0.095f * h),
                alpha = alpha,
            )
            drawOval(
                color = Color(0xFFC9ECFF),
                topLeft = Offset(0.25f * w, 0.735f * h),
                size = Size(0.04f * w, 0.06f * h),
                alpha = alpha,
            )
            drawOval(
                color = Color(0xFFC9ECFF),
                topLeft = Offset(0.71f * w, 0.735f * h),
                size = Size(0.04f * w, 0.06f * h),
                alpha = alpha,
            )
        }
    }
}
