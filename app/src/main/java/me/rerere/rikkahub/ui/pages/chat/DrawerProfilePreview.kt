package me.rerere.rikkahub.ui.pages.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.DrawerAppearance
import me.rerere.rikkahub.data.model.DrawerSticker
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.theme.OfflineRosePalette
import kotlin.time.Clock
import java.io.File

/** 与侧栏卡片保持一致的固定比例；尺寸都按卡片宽度推导，预览与实际界面共用这份布局。 */
private const val DRAWER_PLATE_ASPECT = 752f / 534f
private const val DRAWER_CARD_ASPECT = 1.58f
private val DrawerTextStrong = Color(0xFF6E4A54)
private val DrawerTextWeak = Color(0xFF8A616C)
private val DrawerAccent = Color(0xFFB36A82)
private val DrawerBacking = Color(0xD9FFF9F7)
private val DrawerAvatarShadow = Color(0x24825260)

/**
 * 侧栏顶部资料卡。侧栏直接显示它；工坊页面也直接复用同一件组件，所以预览上看到的换图、
 * 配色、圆角、描边与贴纸位置也就是保存后侧栏里的结果。
 */
@Composable
internal fun DrawerProfilePreview(
    assistantName: String,
    assistantAvatar: Avatar,
    userName: String,
    userAvatar: Avatar,
    anniversaryDate: String,
    onAnniversarySet: (String) -> Unit,
    appearance: DrawerAppearance,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    editable: Boolean = false,
    onUpdateUserAvatar: ((Avatar) -> Unit)? = null,
    onUpdateAssistantAvatar: ((Avatar) -> Unit)? = null,
    onEditNickname: (() -> Unit)? = null,
    selectedStickerId: String? = null,
    onSelectSticker: (String?) -> Unit = {},
    onStickerChange: (DrawerSticker) -> Unit = {},
    dark: Boolean = LocalOfflineChat.current,
) {
    val config = remember(appearance) { appearance.normalized() }
    val shape = RoundedCornerShape(config.cornerRadiusDp.dp)
    val backgroundColor = if (dark) {
        config.darkBackgroundColor?.let { Color(it.toInt()) } ?: Color(0xF5241722)
    } else {
        config.backgroundColor?.let { Color(it.toInt()) } ?: MaterialTheme.colorScheme.surfaceContainerLow
    }
    val primaryText = if (dark) {
        config.darkTextColor?.let { Color(it.toInt()) } ?: Color(0xFFF7E6EE)
    } else {
        config.textColor?.let { Color(it.toInt()) } ?: DrawerTextStrong
    }
    val secondaryText = if (dark) {
        (config.darkTextColor?.let { Color(it.toInt()) } ?: Color(0xFFD8B8C8)).copy(alpha = 0.82f)
    } else {
        config.textColor?.let { Color(it.toInt()).copy(alpha = 0.8f) } ?: DrawerTextWeak
    }
    val accent = if (dark) {
        (config.darkTextColor?.let { Color(it.toInt()) } ?: Color(0xFFE3B0C5)).copy(alpha = 0.9f)
    } else {
        config.textColor?.let { Color(it.toInt()).copy(alpha = 0.9f) } ?: DrawerAccent
    }
    val backing = if (dark) Color(0xD1261823) else DrawerBacking
    val borderColor = if (dark) {
        config.darkBorderColor?.let { Color(it.toInt()) } ?: OfflineRosePalette.GlassBorder
    } else {
        config.borderColor?.let { Color(it.toInt()) }
    }
    val borderWidth = config.borderWidthDp
    // 客厅与卧室各用各的一套贴纸；未加过卧室贴纸时卧室不会意外继承客厅那一套。
    val stickers = config.stickersFor(dark)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 24.dp),
    ) {
        val cardWidth = maxWidth
        val cardHeight = cardWidth / DRAWER_CARD_ASPECT
        val plateWidth = cardWidth * 0.66f
        val plateHeight = plateWidth / DRAWER_PLATE_ASPECT
        // 头像保持上一版的 80% 左右；整体内容在卡片里垂直居中，而不是贴住顶部。
        val avatarSize = plateWidth * 0.33f
        val cardShape = shape
        val widthPx = with(LocalDensity.current) { cardWidth.toPx() }
        val heightPx = with(LocalDensity.current) { cardHeight.toPx() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight)
                .clip(cardShape),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(cardShape)
                    .background(backgroundColor.copy(alpha = backgroundColor.alpha * config.opacity)),
            ) {
                if (config.backgroundImage.isNotBlank()) {
                    AsyncImage(
                        model = imageModel(config.backgroundImage),
                        contentDescription = "侧栏卡片背景",
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer { alpha = config.opacity },
                        contentScale = ContentScale.Crop,
                    )
                }
            }

            if (borderWidth > 0f && borderColor != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(borderWidth.dp, borderColor, cardShape),
                )
            }

            // 编辑时空点取消选中。放在最底层，这样头像、昵称与贴纸等真正可交互的元素仍在上层。
            if (editable && onClick == null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = true)
                                onSelectSticker(null)
                            }
                        },
                )
            }

            // 客厅保留奶白瓷盘；卧室换成暗色半透明圆角底，避免亮白块刺眼。
            if (!dark) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(plateWidth)
                        .height(plateHeight),
                ) {
                    Image(
                        painter = painterResource(R.drawable.plate_1),
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.FillBounds,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .then(if (dark) Modifier.width(plateWidth) else Modifier)
                    .then(
                        if (dark) {
                            Modifier
                                .background(backing, RoundedCornerShape(26.dp))
                                .padding(horizontal = 12.dp, vertical = 14.dp)
                        } else {
                            Modifier.padding(horizontal = 12.dp)
                        }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(0.dp),
            ) {
                Row(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DrawerBorderedAvatar(Modifier.size(avatarSize), dark = dark) {
                        UIAvatar(
                            name = assistantName,
                            value = assistantAvatar,
                            onUpdate = onUpdateAssistantAvatar,
                            showEditIndicator = editable,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    DrawerBorderedAvatar(Modifier.size(avatarSize), dark = dark) {
                        UIAvatar(
                            name = userName,
                            value = userAvatar,
                            onUpdate = onUpdateUserAvatar,
                            showEditIndicator = editable,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(backing)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(0.dp),
                ) {
                    val nameModifier = if (onEditNickname != null) {
                        Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onEditNickname() }
                            .padding(horizontal = 6.dp)
                    } else {
                        Modifier.padding(horizontal = 6.dp)
                    }
                    Row(
                        modifier = nameModifier,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "$assistantName · $userName",
                            style = MaterialTheme.typography.titleSmall,
                            lineHeight = 18.sp,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    DrawerAnniversaryRow(
                        anniversaryDate = anniversaryDate,
                        onSet = onAnniversarySet,
                        textColor = secondaryText,
                        accent = accent,
                    )
                }
            }

            stickers.forEachIndexed { index, sticker ->
                val selected = editable && selectedStickerId == sticker.id
                DrawerStickerLayer(
                    sticker = sticker,
                    index = index,
                    cardWidth = cardWidth,
                    cardHeight = cardHeight,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    editable = editable,
                    selected = selected,
                    onSelect = { onSelectSticker(sticker.id) },
                    onChange = onStickerChange,
                )
            }

            // 整卡的实际侧栏入口：覆盖层在最上方，任何位置（含头像、名字）都先进入工坊。
            if (onClick != null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(cardShape)
                        .clickable(onClickLabel = "编辑侧栏卡片", onClick = onClick),
                )
            }
        }
    }
}

/** 白瓷盘上的双头像：统一白描边与柔和暖粉投影，里面仍是原有的 UIAvatar。 */
@Composable
private fun DrawerBorderedAvatar(
    modifier: Modifier = Modifier,
    dark: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shadowColor = if (dark) Color(0x770D0710) else DrawerAvatarShadow
    Box(
        modifier = modifier
            .shadow(
                elevation = if (dark) 5.dp else 8.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            )
            .clip(CircleShape)
            .background(if (dark) Color(0xFF352433) else Color.White)
            .then(
                if (dark) {
                    Modifier.border(1.dp, OfflineRosePalette.GlassBorder, CircleShape)
                } else {
                    Modifier
                }
            )
            .padding(2.5.dp)
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun DrawerStickerLayer(
    sticker: DrawerSticker,
    index: Int,
    cardWidth: Dp,
    cardHeight: Dp,
    widthPx: Float,
    heightPx: Float,
    editable: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onChange: (DrawerSticker) -> Unit,
) {
    val w = cardWidth * sticker.sizeFraction
    val h = w / sticker.aspectRatio.coerceAtLeast(0.1f)
    val left = cardWidth * sticker.xFraction - w / 2f
    val top = cardHeight * sticker.yFraction - h / 2f
    val accent = MaterialTheme.colorScheme.primary
    val currentSticker by rememberUpdatedState(sticker)
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnSelect by rememberUpdatedState(onSelect)

    Box(
        modifier = Modifier
            .offset(x = left, y = top)
            .width(w)
            .height(h)
            .rotate(sticker.rotation)
            .then(
                if (selected) {
                    Modifier.border(1.dp, accent, RoundedCornerShape(6.dp))
                } else {
                    Modifier
                }
            )
            .then(
                if (editable) {
                    Modifier.pointerInput(sticker.id, widthPx, heightPx) {
                        detectDrawerStickerTapOrDrag(
                            onTap = { currentOnSelect() },
                            onDragStart = { currentOnSelect() },
                            onDrag = { delta ->
                                val config = currentSticker
                                currentOnChange(
                                    config.copy(
                                        xFraction = (config.xFraction + delta.x / widthPx).coerceIn(0f, 1f),
                                        yFraction = (config.yFraction + delta.y / heightPx).coerceIn(0f, 1f),
                                    )
                                )
                            },
                        )
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = imageModel(sticker.imagePath),
            contentDescription = "侧栏贴纸 ${index + 1}",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
    }
}

private suspend fun PointerInputScope.detectDrawerStickerTapOrDrag(
    onTap: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Offset) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var dragging = false
        var last = down.position
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (!dragging) {
                    change.consume()
                    onTap()
                } else {
                    change.consume()
                }
                break
            }
            if (change.isConsumed) break
            if (!dragging) {
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    dragging = true
                    onDragStart()
                    onDrag(change.position - down.position)
                    last = change.position
                    change.consume()
                }
            } else {
                onDrag(change.position - last)
                last = change.position
                change.consume()
            }
        }
    }
}

private fun imageModel(path: String): Any {
    val file = File(path)
    return if (file.isFile) file else path
}

@Composable
private fun DrawerAnniversaryRow(
    anniversaryDate: String,
    onSet: (String) -> Unit,
    textColor: Color,
    accent: Color,
) {
    var showDialog by remember { mutableStateOf(false) }
    val days = remember(anniversaryDate) {
        runCatching {
            val start = LocalDate.parse(anniversaryDate)
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            today.toEpochDays() - start.toEpochDays() + 1
        }.getOrNull()
    }
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable { showDialog = true }
            .padding(horizontal = 6.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_heart),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = accent,
        )
        Text(
            text = if (days != null && days > 0) "与你相遇第 $days 天" else "点此设置相遇纪念日",
            style = MaterialTheme.typography.labelMedium,
            lineHeight = 16.sp,
            color = textColor,
        )
    }
    if (showDialog) {
        var input by remember { mutableStateOf(anniversaryDate) }
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("相遇纪念日") },
            text = {
                Column {
                    Text("填你们相遇的日期，格式 2026-12-12")
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        placeholder = { Text("YYYY-MM-DD") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = input.trim()
                        if (runCatching { LocalDate.parse(trimmed) }.isSuccess) {
                            onSet(trimmed)
                            showDialog = false
                        }
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            onSet("")
                            showDialog = false
                        }
                    ) { Text("清除日期") }
                    TextButton(onClick = { showDialog = false }) { Text("取消") }
                }
            },
        )
    }
}
