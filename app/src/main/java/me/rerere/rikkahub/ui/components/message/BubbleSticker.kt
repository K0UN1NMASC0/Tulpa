package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.BubbleSide
import me.rerere.rikkahub.data.model.BubbleStickerConfig
import java.io.File

/**
 * 气泡外的小贴纸图片。自定义图片失效时回退到同一侧的内置翅膀，不让气泡缺一块。
 */
@Composable
internal fun BubbleStickerImage(
    sticker: BubbleStickerConfig,
    side: BubbleSide,
    modifier: Modifier = Modifier,
) {
    val path = sticker.imagePath
    val file = remember(path) { path?.let { File(it).takeIf(File::isFile) } }
    var failed by remember(path) { mutableStateOf(false) }
    if (file != null && !failed) {
        AsyncImage(
            model = file,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier,
            onError = { failed = true },
        )
    } else {
        Image(
            painter = painterResource(
                if (side == BubbleSide.USER) R.drawable.bubble_wing_pink else R.drawable.bubble_wing_white
            ),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    }
}

/**
 * 把贴纸画在气泡外面，不裁剪、不参与测量。位置以气泡外框归一化，气泡变长时会跟着气泡走。
 * 我的气泡以右上角为锚点，TA 的气泡以左上角为锚点。
 */
@Composable
internal fun BubbleStickerHost(
    sticker: BubbleStickerConfig,
    side: BubbleSide,
    modifier: Modifier = Modifier,
) {
    val current = sticker.normalized()
    if (!current.enabled) return

    BoxWithConstraints(modifier = modifier) {
        if (maxWidth <= 0.dp || maxHeight <= 0.dp) return@BoxWithConstraints
        val stickerSize = (BubbleStickerConfig.BASE_SIZE_DP * current.sizeScale).dp
        val anchorX = if (side == BubbleSide.USER) 1f - current.xFraction else current.xFraction
        val centerX = maxWidth * anchorX
        val centerY = maxHeight * current.yFraction
        Box(
            modifier = Modifier
                .offset(x = centerX - stickerSize / 2, y = centerY - stickerSize / 2)
                .size(stickerSize),
        ) {
            BubbleStickerImage(sticker = current, side = side, modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * 给任意普通气泡内容套上贴纸。外层负责留出贴纸溢出的绘制空间，内层测量尺寸不变。
 */
@Composable
internal fun BubbleStickerFrame(
    sticker: BubbleStickerConfig,
    side: BubbleSide,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier) {
        content()
        BubbleStickerHost(
            sticker = sticker,
            side = side,
            modifier = Modifier.matchParentSize(),
        )
    }
}

/**
 * 编辑器里可交互的预览贴纸：点选、单指拖动位置。大小用旁边滑杆调整。
 * 点空白处取消选择由外层的预览区域处理。左右留白对齐聊天页的气泡边距（原为 44dp 的编辑器留白，
 * 会把预览气泡压得很窄），贴纸溢出的部分也能点到。
 */
@Composable
internal fun EditableBubbleStickerFrame(
    side: BubbleSide,
    sticker: BubbleStickerConfig,
    selected: Boolean,
    onSelect: (BubbleSide) -> Unit,
    onChange: (BubbleSide, BubbleStickerConfig) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val accent = MaterialTheme.colorScheme.primary
    var bubbleSize by remember { mutableStateOf(IntSize.Zero) }
    // 拖动过程只改这一份本地像素位移；不再每次移动都写回设置，避免整页重组和坐标取整抖动。
    var dragTranslation by remember(side) { mutableStateOf(Offset.Zero) }
    var dragStart by remember(side) { mutableStateOf<BubbleStickerConfig?>(null) }
    val currentSticker by rememberUpdatedState(sticker.normalized())
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val current = currentSticker

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
    ) {
        Box(
            modifier = Modifier
                .align(if (side == BubbleSide.USER) Alignment.TopEnd else Alignment.TopStart)
                .onSizeChanged { bubbleSize = it },
        ) {
            content()
        }

        if (current.enabled && bubbleSize.width > 0 && bubbleSize.height > 0) {
            val bubbleWidth = with(density) { bubbleSize.width.toDp() }
            val bubbleHeight = with(density) { bubbleSize.height.toDp() }
            val originX = if (side == BubbleSide.USER) maxWidth - bubbleWidth else 0.dp
            val stickerSize = (BubbleStickerConfig.BASE_SIZE_DP * current.sizeScale).dp
            val anchorX = if (side == BubbleSide.USER) 1f - current.xFraction else current.xFraction
            val centerX = originX + bubbleWidth * anchorX
            val centerY = bubbleHeight * current.yFraction
            val widthPx = bubbleSize.width.toFloat()
            val heightPx = bubbleSize.height.toFloat()

            Box(
                modifier = Modifier
                    .offset(
                        x = centerX - stickerSize / 2 - 4.dp,
                        y = centerY - stickerSize / 2 - 4.dp,
                    )
                    .size(stickerSize + 8.dp)
                    .graphicsLayer {
                        translationX = dragTranslation.x
                        translationY = dragTranslation.y
                    }
                    .then(
                        if (selected) {
                            Modifier.drawBehind {
                                val strokeWidth = 1.25.dp.toPx()
                                drawRoundRect(
                                    color = accent,
                                    topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                                    size = Size(size.width - strokeWidth, size.height - strokeWidth),
                                    cornerRadius = CornerRadius(8.dp.toPx()),
                                    style = Stroke(
                                        width = strokeWidth,
                                        pathEffect = PathEffect.dashPathEffect(
                                            floatArrayOf(5.dp.toPx(), 4.dp.toPx()),
                                        ),
                                    ),
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
                    .pointerInput(side, bubbleSize) {
                        detectStickerTapOrDrag(
                            onTap = { currentOnSelect(side) },
                            onDragStart = {
                                currentOnSelect(side)
                                dragStart = currentSticker
                                dragTranslation = Offset.Zero
                            },
                            onDrag = { delta ->
                                dragTranslation += delta
                            },
                            onDragEnd = {
                                val config = dragStart
                                if (config != null && dragTranslation != Offset.Zero) {
                                    val nextX = config.xFraction +
                                        (if (side == BubbleSide.USER) -dragTranslation.x else dragTranslation.x) / widthPx
                                    val nextY = config.yFraction + dragTranslation.y / heightPx
                                    currentOnChange(
                                        side,
                                        config.copy(xFraction = nextX, yFraction = nextY).normalized(),
                                    )
                                }
                                dragStart = null
                                dragTranslation = Offset.Zero
                            },
                            onDragCancel = {
                                // 手势被系统打断时也把已经拖到的位置落盘，避免松手后弹回。
                                val config = dragStart
                                if (config != null && dragTranslation != Offset.Zero) {
                                    val nextX = config.xFraction +
                                        (if (side == BubbleSide.USER) -dragTranslation.x else dragTranslation.x) / widthPx
                                    val nextY = config.yFraction + dragTranslation.y / heightPx
                                    currentOnChange(
                                        side,
                                        config.copy(xFraction = nextX, yFraction = nextY).normalized(),
                                    )
                                }
                                dragStart = null
                                dragTranslation = Offset.Zero
                            },
                        )
                    }
                    .semantics {
                        contentDescription = if (side == BubbleSide.USER) {
                            "我的气泡贴纸，可拖动调整位置"
                        } else {
                            "TA 的气泡贴纸，可拖动调整位置"
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                BubbleStickerImage(
                    sticker = current,
                    side = side,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                )

            }
        }
    }
}

/**
 * 在贴纸自己身上区分「点一下」和「拖动」。拖动开始后立即 consume，避免外层列表抢走事件；
 * 点完也 consume，配合预览空白区的点按处理执行取消选中。
 */
private suspend fun PointerInputScope.detectStickerTapOrDrag(
    onTap: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var dragging = false
        var last = down.position
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: run {
                if (dragging) onDragCancel()
                break
            }
            if (!change.pressed) {
                if (!dragging) {
                    change.consume()
                    onTap()
                } else {
                    change.consume()
                    onDragEnd()
                }
                break
            }
            if (change.isConsumed) {
                if (dragging) onDragCancel()
                break
            }
            if (!dragging) {
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    dragging = true
                    onDragStart()
                    onDrag(change.position - down.position)
                    change.consume()
                }
                last = change.position
            } else {
                onDrag(change.position - last)
                change.consume()
                last = change.position
            }
        }
    }
}
