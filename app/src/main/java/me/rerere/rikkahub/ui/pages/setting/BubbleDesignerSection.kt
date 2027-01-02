package me.rerere.rikkahub.ui.pages.setting

import android.graphics.Color as AndroidColor
import me.rerere.rikkahub.ui.context.showMood
import me.rerere.rikkahub.ui.context.withUiMood

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dokar.sonner.ToastType
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.datastore.getCurrentChatModel
import me.rerere.rikkahub.data.model.BubbleColorConfig
import me.rerere.rikkahub.data.model.BubblePreset
import me.rerere.rikkahub.data.model.BubbleSide
import me.rerere.rikkahub.data.model.BubbleStickerConfig
import me.rerere.rikkahub.data.model.InputBarButtonColors
import me.rerere.rikkahub.data.model.InputBarColors
import me.rerere.rikkahub.data.model.InputBarPart
import me.rerere.rikkahub.data.model.bubbleColorToHex
import me.rerere.rikkahub.data.model.buttonColors
import me.rerere.rikkahub.data.model.effectiveAiBorderColor
import me.rerere.rikkahub.data.model.effectiveAiSticker
import me.rerere.rikkahub.data.model.effectiveUserBorderColor
import me.rerere.rikkahub.data.model.effectiveUserSticker
import me.rerere.rikkahub.data.model.materializedForEditing
import me.rerere.rikkahub.data.model.parseBubbleColorHex
import me.rerere.rikkahub.data.model.stickerFor
import me.rerere.rikkahub.data.model.toBubblePreset
import me.rerere.rikkahub.data.model.toInputBarColorLong
import me.rerere.rikkahub.data.model.withButtonColors
import me.rerere.rikkahub.data.model.withBorderColor
import me.rerere.rikkahub.data.model.withSticker
import me.rerere.rikkahub.ui.components.ai.TablerIcons
import me.rerere.rikkahub.ui.components.ai.ChatInputBarPreview
import me.rerere.rikkahub.ui.components.message.ChatMessageAssistantAvatar
import me.rerere.rikkahub.ui.components.message.ChatMessageUserAvatar
import me.rerere.rikkahub.ui.components.message.EditableBubbleStickerFrame
import me.rerere.rikkahub.ui.components.message.RenderAiTextSegment
import me.rerere.rikkahub.ui.components.message.UserMessageTextBubble
import me.rerere.rikkahub.ui.components.ui.rememberGalleryImagePicker
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.pages.chat.AssistantBackground
import me.rerere.rikkahub.ui.theme.LocalChatFontFamily
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.ui.theme.rememberChatFontFamily
import me.rerere.rikkahub.utils.BubbleStickerStorage
import me.rerere.rikkahub.utils.StickerImportResult
import me.rerere.rikkahub.utils.toMessageTimeString
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private enum class BubbleColorTarget(val title: String, val hint: String, val canBeNone: Boolean = false) {
    USER_BUBBLE("我的气泡底色", "点色块或输入色号，预览会立刻更新。"),
    USER_TEXT("我的文字颜色", "点色块或输入色号，预览会立刻更新。"),
    AI_BUBBLE("TA 的气泡底色", "点色块或输入色号，预览会立刻更新。"),
    AI_TEXT("TA 的原文颜色", "译文会自动用这个颜色再浅一点。"),
    USER_BORDER("我的气泡边框", "边框固定 1dp；可以选颜色，也可以设为无边框。", true),
    AI_BORDER("TA 的气泡边框", "边框固定 1dp；可以选颜色，也可以设为无边框。", true),
}

private fun BubbleColorConfig.colorValue(target: BubbleColorTarget): Long = when (target) {
    BubbleColorTarget.USER_BUBBLE -> userBubbleColor
    BubbleColorTarget.USER_TEXT -> userTextColor
    BubbleColorTarget.AI_BUBBLE -> aiBubbleColor
    BubbleColorTarget.AI_TEXT -> aiTextColor
    BubbleColorTarget.USER_BORDER -> effectiveUserBorderColor
    BubbleColorTarget.AI_BORDER -> effectiveAiBorderColor
}

private fun BubbleColorConfig.withColorValue(target: BubbleColorTarget, value: Long): BubbleColorConfig = when (target) {
    BubbleColorTarget.USER_BUBBLE -> copy(userBubbleColor = value)
    BubbleColorTarget.USER_TEXT -> copy(userTextColor = value)
    BubbleColorTarget.AI_BUBBLE -> copy(aiBubbleColor = value)
    BubbleColorTarget.AI_TEXT -> copy(aiTextColor = value)
    BubbleColorTarget.USER_BORDER -> withBorderColor(BubbleSide.USER, value)
    BubbleColorTarget.AI_BORDER -> withBorderColor(BubbleSide.AI, value)
}

private val bubbleSwatches = listOf(
    0xFFFFFFFFL, 0xFFFFF8F1L, 0xFFFFF0F4L, 0xFFFCE5EBL, 0xFFF5D6E0L, 0xFFEEC7D4L,
    0xFFE7C9CFL, 0xFFDDAEBFL, 0xFFC98FA4L, 0xFFA36779L, 0xFF8C4C60L, 0xFF6E3A4EL,
    0xFFFFF6D8L, 0xFFFFE7B4L, 0xFFF6D5FFL, 0xFFE8DEFFL, 0xFFD4F5E9L, 0xFFDCEEFBL,
    0xFFB7C7E1L, 0xFF9BAEC8L, 0xFF4A5568L, 0xFF2D2D2DL, 0xFF1A1A1AL, 0xFF000000L,
)

private enum class InputBarColorField { BACKGROUND, CIRCLE, ICON }

private fun InputBarPart.editorLabel(): String = when (this) {
    InputBarPart.SURFACE -> "底栏"
    InputBarPart.CAT -> "猫咪"
    InputBarPart.STAR -> "星芒"
    InputBarPart.BULB -> "灯泡"
    InputBarPart.PLUS -> "加号"
    InputBarPart.SEND -> "发送"
}

/**
 * 「美化 → 气泡配色」预设条下面的原生编辑器。
 * 所有样式改动都会直接写进 displaySetting，所以上方的预设条、下面的预览和聊天界面使用同一份数据。
 */
@Composable
internal fun BubbleDesignerSection(
    displaySetting: DisplaySetting,
    settings: Settings,
    onDisplaySettingChange: (DisplaySetting) -> Unit,
    modifier: Modifier = Modifier,
) {
    val config = displaySetting.bubbleColorConfig
    val customPresets = displaySetting.customBubblePresets
    val customIds = customPresets.mapTo(mutableSetOf()) { it.id }
    var editingTarget by remember { mutableStateOf<BubbleColorTarget?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var selectedSide by remember { mutableStateOf<BubbleSide?>(null) }
    var previewOnWallpaper by remember { mutableStateOf(true) }
    var selectedBarPart by remember { mutableStateOf(InputBarPart.SURFACE) }
    var selectedBarField by remember { mutableStateOf(InputBarColorField.BACKGROUND) }
    var pendingImportSide by remember { mutableStateOf<BubbleSide?>(null) }
    // 颜色弹窗拖动取色时只把临时配色喂给预览，确认后才真正写入设置，取消即可原样返回。
    var previewBubbleConfig by remember { mutableStateOf<BubbleColorConfig?>(null) }
    val toaster = LocalToaster.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasChatWallpaper = remember(settings) {
        settings.getCurrentAssistant().let { it.useGradientBackground || it.background != null }
    }

    LaunchedEffect(config.presetId) {
        selectedSide = null
    }

    fun updateConfig(newConfig: BubbleColorConfig) {
        onDisplaySettingChange(displaySetting.copy(bubbleColorConfig = newConfig))
    }

    fun updateBubbleStyle(transform: (BubbleColorConfig) -> BubbleColorConfig) {
        val materialized = config.materializedForEditing()
        val changed = transform(materialized)
        if (changed == materialized) return
        val presetId = if (config.presetId in customIds) config.presetId else BubbleColorConfig.CUSTOM_PRESET_ID
        updateConfig(changed.copy(presetId = presetId, enabled = true))
    }

    fun updateSticker(side: BubbleSide, sticker: BubbleStickerConfig) {
        updateBubbleStyle { it.withSticker(side, sticker) }
    }

    val darkTheme = LocalDarkMode.current
    val inputBarColors = displaySetting.inputBarAppearance.colorsFor(darkTheme)
    val themeSendColors = InputBarButtonColors(
        circleColor = MaterialTheme.colorScheme.primary.toInputBarColorLong(),
        iconColor = MaterialTheme.colorScheme.onPrimary.toInputBarColorLong(),
    )
    val selectedPartColors = inputBarColors.buttonColors(selectedBarPart) ?: themeSendColors
    val activeBarField = if (selectedBarPart == InputBarPart.SURFACE) {
        InputBarColorField.BACKGROUND
    } else {
        selectedBarField
    }
    val activeBarColor = when (activeBarField) {
        InputBarColorField.BACKGROUND -> inputBarColors.surfaceColor
        InputBarColorField.CIRCLE -> selectedPartColors.circleColor
        InputBarColorField.ICON -> selectedPartColors.iconColor
    }

    fun selectBarPart(part: InputBarPart) {
        selectedBarPart = part
        selectedBarField = if (part == InputBarPart.SURFACE) InputBarColorField.BACKGROUND else InputBarColorField.CIRCLE
    }

    fun updateBarColor(value: Long) {
        val base = displaySetting.inputBarAppearance.colorsFor(darkTheme)
        val updated = if (selectedBarPart == InputBarPart.SURFACE) {
            base.copy(surfaceColor = value)
        } else {
            val original = base.buttonColors(selectedBarPart) ?: themeSendColors
            val updatedButton = when (activeBarField) {
                InputBarColorField.CIRCLE -> original.copy(circleColor = value)
                InputBarColorField.ICON -> original.copy(iconColor = value)
                InputBarColorField.BACKGROUND -> original
            }
            base.withButtonColors(selectedBarPart, updatedButton)
        }
        onDisplaySettingChange(
            displaySetting.copy(
                inputBarAppearance = displaySetting.inputBarAppearance.withColors(darkTheme, updated),
            )
        )
    }

    fun resetBarColors() {
        onDisplaySettingChange(
            displaySetting.copy(
                inputBarAppearance = displaySetting.inputBarAppearance.withColors(
                    darkTheme,
                    InputBarColors.defaults(darkTheme),
                ),
            )
        )
    }

    fun updateSavedColors(colors: List<Long>) {
        onDisplaySettingChange(displaySetting.copy(savedBubbleColors = colors))
    }

    val launchStickerPicker = rememberGalleryImagePicker { uri ->
        val side = pendingImportSide
        pendingImportSide = null
        if (uri != null && side != null) {
            scope.launch {
                when (val result = BubbleStickerStorage.importImage(context, uri)) {
                    is StickerImportResult.Success -> {
                        updateSticker(
                            side,
                            config.stickerFor(side).copy(imagePath = result.imagePath, enabled = true),
                        )
                        selectedSide = side
                        toaster.showMood("贴纸已更新", type = ToastType.Success)
                    }
                    is StickerImportResult.Failure -> {
                        toaster.showMood(result.message, type = ToastType.Error)
                    }
                }
            }
        }
    }

    val activePreset = customPresets.firstOrNull { it.id == config.presetId }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "气泡工坊",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "调底色、边框、圆角和贴纸；改动自动保存。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = TablerIcons.Sparkles,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "实时预览",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            BubbleLivePreview(
                displaySetting = previewBubbleConfig?.let { displaySetting.copy(bubbleColorConfig = it) }
                    ?: displaySetting,
                settings = settings,
                selectedSide = selectedSide,
                onSelectSide = { selectedSide = it },
                onStickerChange = { side, sticker -> updateSticker(side, sticker) },
                useChatWallpaper = previewOnWallpaper && hasChatWallpaper,
                hasChatWallpaper = hasChatWallpaper,
                onToggleBackground = { if (hasChatWallpaper) previewOnWallpaper = !previewOnWallpaper },
                selectedBarPart = selectedBarPart,
                onSelectBarPart = { selectBarPart(it) },
            )

            InputBarPaletteEditor(
                selectedPart = selectedBarPart,
                partColors = selectedPartColors,
                activeField = activeBarField,
                activeColor = activeBarColor,
                onSelectPart = { selectBarPart(it) },
                onSelectField = { selectedBarField = it },
                onColorChange = { updateBarColor(it) },
                onReset = { resetBarColors() },
                savedColors = displaySetting.savedBubbleColors,
                onSavedColorsChange = { updateSavedColors(it) },
            )
            selectedSide?.let { side ->
                val selectedSticker = config.stickerFor(side)
                if (selectedSticker.enabled) {
                    val scaleRange = BubbleStickerConfig.MIN_SCALE..BubbleStickerConfig.MAX_SCALE
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f)) {
                            BubbleStyleSlider(
                                label = "贴纸大小",
                                valueText = "${(selectedSticker.sizeScale * 100).roundToInt()}%",
                                value = selectedSticker.sizeScale.coerceIn(scaleRange.start, scaleRange.endInclusive),
                                valueRange = scaleRange,
                                steps = 20,
                                onValueChange = { value ->
                                    updateSticker(side, selectedSticker.copy(sizeScale = value))
                                },
                            )
                        }
                        TextButton(
                            onClick = {
                                updateSticker(
                                    side,
                                    selectedSticker.copy(
                                        xFraction = BubbleStickerConfig.DEFAULT.xFraction,
                                        yFraction = BubbleStickerConfig.DEFAULT.yFraction,
                                        sizeScale = 1f,
                                    )
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text("重置", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            if (!config.enabled) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "自定义气泡配色当前已关闭，预览使用主题默认色；编辑下面任意一项会自动打开。",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            Text(
                text = "我的气泡",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BubbleColorRow("底色", config.userBubbleColor) { editingTarget = BubbleColorTarget.USER_BUBBLE }
                BubbleColorRow("文字", config.userTextColor) { editingTarget = BubbleColorTarget.USER_TEXT }
                BubbleColorRow(
                    label = "边框",
                    value = config.effectiveUserBorderColor,
                    noneLabel = "无边框",
                    onClick = { editingTarget = BubbleColorTarget.USER_BORDER },
                )
                BubbleStickerEditor(
                    sticker = config.effectiveUserSticker,
                    onEnabledChange = { enabled ->
                        updateSticker(BubbleSide.USER, config.effectiveUserSticker.copy(enabled = enabled))
                        if (!enabled && selectedSide == BubbleSide.USER) selectedSide = null
                    },
                    onPickImage = {
                        pendingImportSide = BubbleSide.USER
                        launchStickerPicker()
                    },
                    onReset = {
                        updateSticker(BubbleSide.USER, BubbleStickerConfig.DEFAULT)
                        selectedSide = BubbleSide.USER
                    },
                    onRemove = {
                        updateSticker(BubbleSide.USER, config.effectiveUserSticker.copy(enabled = false))
                        selectedSide = null
                    },
                )
            }

            Text(
                text = "TA 的气泡",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BubbleColorRow("底色", config.aiBubbleColor) { editingTarget = BubbleColorTarget.AI_BUBBLE }
                BubbleColorRow("文字", config.aiTextColor) { editingTarget = BubbleColorTarget.AI_TEXT }
                BubbleColorRow(
                    label = "边框",
                    value = config.effectiveAiBorderColor,
                    noneLabel = "无边框",
                    onClick = { editingTarget = BubbleColorTarget.AI_BORDER },
                )
                BubbleStickerEditor(
                    sticker = config.effectiveAiSticker,
                    onEnabledChange = { enabled ->
                        updateSticker(BubbleSide.AI, config.effectiveAiSticker.copy(enabled = enabled))
                        if (!enabled && selectedSide == BubbleSide.AI) selectedSide = null
                    },
                    onPickImage = {
                        pendingImportSide = BubbleSide.AI
                        launchStickerPicker()
                    },
                    onReset = {
                        updateSticker(BubbleSide.AI, BubbleStickerConfig.DEFAULT)
                        selectedSide = BubbleSide.AI
                    },
                    onRemove = {
                        updateSticker(BubbleSide.AI, config.effectiveAiSticker.copy(enabled = false))
                        selectedSide = null
                    },
                )
            }

            BubbleStyleSlider(
                label = "气泡圆角",
                valueText = "${config.cornerRadius.coerceIn(0, 28)} dp",
                value = config.cornerRadius.coerceIn(0, 28).toFloat(),
                valueRange = 0f..28f,
                steps = 27,
                onValueChange = { value ->
                    updateBubbleStyle { it.copy(cornerRadius = value.roundToInt()) }
                },
            )

            BubbleStyleSlider(
                label = "气泡不透明度",
                valueText = "${(displaySetting.bubbleOpacity.coerceIn(0.1f, 1f) * 100).roundToInt()}%",
                value = displaySetting.bubbleOpacity.coerceIn(0.1f, 1f),
                valueRange = 0.1f..1f,
                steps = 8,
                onValueChange = { value ->
                    onDisplaySettingChange(
                        displaySetting.copy(bubbleOpacity = (value.coerceIn(0.1f, 1f) * 10).roundToInt() / 10f)
                    )
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { showSaveDialog = true },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = TablerIcons.Pencil,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("保存为预设")
                }
                OutlinedButton(
                    onClick = {
                        updateConfig(BubbleColorConfig.DEFAULT.copy(enabled = true))
                        selectedSide = null
                        toaster.showMood("已恢复默认", type = ToastType.Success)
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("恢复默认")
                }
            }
        }
    }

    editingTarget?.let { target ->
        BubbleColorDialog(
            target = target,
            initial = config.colorValue(target),
            savedColors = displaySetting.savedBubbleColors,
            onSavedColorsChange = { updateSavedColors(it) },
            onPreview = { value ->
                val base = previewBubbleConfig ?: config.materializedForEditing()
                previewBubbleConfig = base.withColorValue(target, value).copy(
                    presetId = config.presetId,
                    enabled = true,
                )
            },
            onDismiss = {
                previewBubbleConfig = null
                editingTarget = null
            },
            onConfirm = { value ->
                updateBubbleStyle { it.withColorValue(target, value) }
                previewBubbleConfig = null
                editingTarget = null
            },
        )
    }

    if (showSaveDialog) {
        BubblePresetSaveDialog(
            initialName = activePreset?.name.orEmpty(),
            updating = activePreset != null,
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                val trimmed = name.trim()
                val sameName = customPresets.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
                val id = activePreset?.id ?: sameName?.id ?: "custom_bubble_${UUID.randomUUID()}"
                val materialized = config.materializedForEditing()
                val saved = materialized.toBubblePreset(id, trimmed)
                val nextPresets = customPresets.filterNot { it.id == id } + saved
                onDisplaySettingChange(
                    displaySetting.copy(
                        customBubblePresets = nextPresets,
                        bubbleColorConfig = materialized.copy(
                            presetId = id,
                            enabled = true,
                            cornerRadius = config.cornerRadius.coerceIn(0, 28),
                        ),
                    )
                )
                showSaveDialog = false
                toaster.showMood("已保存气泡预设「$trimmed」", type = ToastType.Success)
            },
        )
    }
}

/**
 * 预览直接复用聊天页的渲染组件（AI 文本气泡、用户文本气泡、头像、字体缩放、时间行），
 * 并使用同一份颜色、透明度、圆角、独立边框和贴纸配置，尽量与真实聊天保持一致。
 * 默认显示当前聊天壁纸；点右上角的「聊天壁纸 / 纯白」胶囊切换背景。
 */
@Composable
private fun BubbleLivePreview(
    displaySetting: DisplaySetting,
    settings: Settings,
    selectedSide: BubbleSide?,
    onSelectSide: (BubbleSide?) -> Unit,
    onStickerChange: (BubbleSide, BubbleStickerConfig) -> Unit,
    useChatWallpaper: Boolean,
    hasChatWallpaper: Boolean,
    onToggleBackground: () -> Unit,
    selectedBarPart: InputBarPart,
    onSelectBarPart: (InputBarPart) -> Unit,
    modifier: Modifier = Modifier,
) {
    val config = displaySetting.bubbleColorConfig
    val colors = MaterialTheme.colorScheme
    val opacity = displaySetting.bubbleOpacity.coerceIn(0f, 1f)
    val scale = displaySetting.fontSizeRatio.coerceIn(0.8f, 1.4f)
    // 与 ChatMessage 相同的字体来源与字号/行高缩放公式。
    val chatFontFamily = LocalChatFontFamily.current ?: rememberChatFontFamily(displaySetting)
    val bubbleTextStyle = LocalTextStyle.current.copy(
        fontSize = LocalTextStyle.current.fontSize * scale,
        lineHeight = LocalTextStyle.current.lineHeight * scale,
        fontFamily = chatFontFamily,
    )
    val userBubbleColor = if (config.enabled) {
        Color(config.userBubbleColor.toInt()).copy(alpha = opacity)
    } else {
        colors.primaryContainer.copy(alpha = opacity)
    }
    val aiBubbleColor = if (config.enabled) {
        Color(config.aiBubbleColor.toInt()).copy(alpha = opacity)
    } else {
        colors.surfaceContainerHigh.copy(alpha = opacity)
    }
    val userTextStyle = if (config.enabled) {
        bubbleTextStyle.copy(color = Color(config.userTextColor.toInt()))
    } else {
        bubbleTextStyle
    }
    val aiTextStyle = if (config.enabled) {
        bubbleTextStyle.copy(color = Color(config.aiTextColor.toInt()))
    } else {
        bubbleTextStyle
    }
    val resolvedAiTextColor = if (aiTextStyle.color != Color.Unspecified) {
        aiTextStyle.color
    } else {
        colors.onSurface
    }
    val translationColor = resolvedAiTextColor.copy(alpha = 0.78f)
    val userBorderColor = config.effectiveUserBorderColor
    val aiBorderColor = config.effectiveAiBorderColor
    val userBubbleBorder = if (config.enabled && userBorderColor != 0L) {
        BorderStroke(1.dp, Color(userBorderColor.toInt()))
    } else {
        null
    }
    val aiBubbleBorder = if (config.enabled && aiBorderColor != 0L) {
        BorderStroke(1.dp, Color(aiBorderColor.toInt()))
    } else {
        null
    }
    val bubbleShape = RoundedCornerShape(
        (if (config.enabled) config.cornerRadius.coerceIn(0, 28) else 16).dp
    )
    val userSticker = if (config.enabled) config.effectiveUserSticker else BubbleStickerConfig.HIDDEN
    val aiSticker = if (config.enabled) config.effectiveAiSticker else BubbleStickerConfig.HIDDEN
    val aiSample = "おかえりなさい。今日はどんな一日だった？"
    val translationSample = "欢迎回来。今天过得怎么样？"
    val userSample = "我回来了。今天的风很舒服。"
    val previewAssistant = settings.getCurrentAssistant()
    val previewModel = settings.getCurrentChatModel()
    val aiPreviewMessage = remember(aiSample) {
        UIMessage(role = MessageRole.ASSISTANT, parts = listOf(UIMessagePart.Text(aiSample)))
    }
    val userPreviewMessage = remember(userSample) {
        UIMessage(role = MessageRole.USER, parts = listOf(UIMessagePart.Text(userSample)))
    }
    val previewTimeText = remember { java.time.LocalDateTime.now().toMessageTimeString() }
    val previewShape = RoundedCornerShape(22.dp)
    val showWallpaper = useChatWallpaper && hasChatWallpaper
    val previewChipText = Color(0xFF7D5967)
    val previewChipBackground = Color(0xF2FFF8FA)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(previewShape),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color.White),
        ) {
            if (showWallpaper) {
                AssistantBackground(setting = settings, modifier = Modifier.fillMaxSize())
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = RoundedCornerShape(50), color = previewChipBackground) {
                    Text(
                        text = "预览",
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = previewChipText,
                        letterSpacing = 2.sp,
                    )
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    onClick = onToggleBackground,
                    shape = RoundedCornerShape(50),
                    color = previewChipBackground,
                    border = BorderStroke(1.dp, Color(0x33C7899F)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (showWallpaper) colors.primary else Color.White)
                                .border(1.dp, Color(0x66C7899F), CircleShape),
                        )
                        Text(
                            text = if (showWallpaper) "聊天壁纸" else "纯白",
                            style = MaterialTheme.typography.labelSmall,
                            color = previewChipText,
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 消息区排布与 ChatList/ChatMessage 相同：4dp 间距、头像行 + 气泡 + 可选时间行。
            ProvideTextStyle(bubbleTextStyle) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            ChatMessageAssistantAvatar(
                                message = aiPreviewMessage,
                                loading = false,
                                model = previewModel,
                                assistant = previewAssistant,
                                modifier = Modifier.weight(1f),
                            )
                            ChatMessageUserAvatar(
                                message = aiPreviewMessage,
                                avatar = displaySetting.userAvatar,
                                nickname = displaySetting.userNickname,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        EditableBubbleStickerFrame(
                            side = BubbleSide.AI,
                            sticker = aiSticker,
                            selected = selectedSide == BubbleSide.AI,
                            onSelect = { onSelectSide(it) },
                            onChange = onStickerChange,
                        ) {
                            RenderAiTextSegment(
                                text = aiSample,
                                sticker = BubbleStickerConfig.HIDDEN,
                                bubbleShape = bubbleShape,
                                bubbleColor = aiBubbleColor,
                                bubbleBorder = aiBubbleBorder,
                                textStyle = aiTextStyle,
                                assistant = previewAssistant,
                                quickMessages = settings.quickMessages,
                                handleClickCitation = {},
                                translation = translationSample,
                                translationColor = translationColor,
                                loading = false,
                            )
                        }
                        if (displaySetting.showDateTimeInMessage) {
                            BubblePreviewTime(text = previewTimeText)
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            ChatMessageAssistantAvatar(
                                message = userPreviewMessage,
                                loading = false,
                                model = previewModel,
                                assistant = previewAssistant,
                                modifier = Modifier.weight(1f),
                            )
                            ChatMessageUserAvatar(
                                message = userPreviewMessage,
                                avatar = displaySetting.userAvatar,
                                nickname = displaySetting.userNickname,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        EditableBubbleStickerFrame(
                            side = BubbleSide.USER,
                            sticker = userSticker,
                            selected = selectedSide == BubbleSide.USER,
                            onSelect = { onSelectSide(it) },
                            onChange = onStickerChange,
                        ) {
                            UserMessageTextBubble(
                                text = userSample,
                                assistant = previewAssistant,
                                quickMessages = settings.quickMessages,
                                sticker = BubbleStickerConfig.HIDDEN,
                                bubbleShape = bubbleShape,
                                bubbleColor = userBubbleColor,
                                bubbleBorder = userBubbleBorder,
                                textStyle = userTextStyle,
                                handleClickCitation = {},
                            )
                        }
                        if (displaySetting.showDateTimeInMessage) {
                            BubblePreviewTime(text = previewTimeText)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            ChatInputBarPreview(
                displaySetting = displaySetting,
                selectedPart = selectedBarPart,
                onSelectPart = onSelectBarPart,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun BubblePreviewTime(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 6.dp, start = 6.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            maxLines = 1,
        )
    }
}
@Composable
private fun BubbleStickerEditor(
    sticker: BubbleStickerConfig,
    onEnabledChange: (Boolean) -> Unit,
    onPickImage: () -> Unit,
    onReset: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "小贴纸",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = sticker.enabled,
                onCheckedChange = onEnabledChange,
            )
        }
        if (sticker.enabled) {
            val isDefault = sticker.copy(enabled = true) == BubbleStickerConfig.DEFAULT
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (sticker.imagePath == null) "内置小翅膀" else "自定义图片",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onPickImage,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text("换图片", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = onReset,
                    enabled = !isDefault,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text("恢复默认", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = onRemove,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text("移除", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun BubbleColorRow(
    label: String,
    value: Long,
    noneLabel: String? = null,
    onClick: () -> Unit,
) {
    val isNone = noneLabel != null && value == 0L
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (isNone) Color.Transparent else Color(value.toInt()))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape,
                )
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = if (isNone) noneLabel.orEmpty() else bubbleColorToHex(value),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "调整",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun InputBarPaletteEditor(
    selectedPart: InputBarPart,
    partColors: InputBarButtonColors,
    activeField: InputBarColorField,
    activeColor: Long,
    savedColors: List<Long>,
    onSavedColorsChange: (List<Long>) -> Unit,
    onSelectPart: (InputBarPart) -> Unit,
    onSelectField: (InputBarColorField) -> Unit,
    onColorChange: (Long) -> Unit,
    onReset: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "底栏配色",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onReset,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text("恢复默认", style = MaterialTheme.typography.labelMedium)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            InputBarPart.entries.forEach { part ->
                val selected = part == selectedPart
                Surface(
                    onClick = { onSelectPart(part) },
                    shape = RoundedCornerShape(50),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 0.dp,
                    border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                ) {
                    Text(
                        text = part.editorLabel(),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (selectedPart == InputBarPart.SURFACE) {
            Text(
                text = "底栏背景",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InputBarColorFieldChip(
                    label = "圆点底色",
                    value = partColors.circleColor,
                    selected = activeField == InputBarColorField.CIRCLE,
                    onClick = { onSelectField(InputBarColorField.CIRCLE) },
                    modifier = Modifier.weight(1f),
                )
                InputBarColorFieldChip(
                    label = "图标颜色",
                    value = partColors.iconColor,
                    selected = activeField == InputBarColorField.ICON,
                    onClick = { onSelectField(InputBarColorField.ICON) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        InputBarInlineColorPicker(
            initial = activeColor,
            resetKey = "${selectedPart.name}-${activeField.name}",
            savedColors = savedColors,
            onSavedColorsChange = onSavedColorsChange,
            onColorChange = onColorChange,
        )
    }
}

@Composable
private fun InputBarColorFieldChip(
    label: String,
    value: Long,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(value.toInt()))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private const val PICKER_FALLBACK_COLOR = 0xFFF4CFDBL
private const val MAX_SAVED_BUBBLE_COLORS = 12

private val hueGradient = listOf(
    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00), Color(0xFF00FFFF),
    Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000),
)

private fun colorHsv(color: Long): FloatArray {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(color.toInt(), hsv)
    return hsv
}

/** 取色器的临时状态；只有确认/实时回调时才把颜色写回设置。 */
private class ColorPickerState(initial: Long) {
    private val startHsv = colorHsv(initial)
    var hue by mutableStateOf(startHsv[0])
    var saturation by mutableStateOf(startHsv[1])
    var value by mutableStateOf(startHsv[2])
    var hex by mutableStateOf(bubbleColorToHex(initial))
    var expanded by mutableStateOf(false)

    fun hsvColor(): Long = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value)).toLong() and 0xFFFFFFFFL

    /** 从完整 RGB 色值同步三个取色分量和色号输入；用于色板/已保存颜色/恢复默认。 */
    fun syncFromColor(color: Long) {
        val hsv = colorHsv(color)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
        hex = bubbleColorToHex(color)
    }

    /** 从取色方块/色相条生成颜色，不回读 HSV，避免灰度时丢失色相。 */
    fun emitHsv(): Long {
        val color = hsvColor()
        hex = bubbleColorToHex(color)
        return color
    }

    /** 手动输入色号时同步 HSV；输入未完成返回 null。 */
    fun updateHex(input: String): Long? {
        hex = input.uppercase()
        val parsed = parseBubbleColorHex(hex) ?: return null
        syncFromColor(parsed)
        return parsed
    }
}

private suspend fun PointerInputScope.trackColorDrag(onPosition: (Offset, androidx.compose.ui.unit.IntSize) -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onPosition(down.position, size)
        down.consume()
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            onPosition(change.position, size)
            change.consume()
        }
    }
}

@Composable
private fun HsvColorPicker(
    hue: Float,
    saturation: Float,
    value: Float,
    onHueChange: (Float) -> Unit,
    onSaturationValueChange: (Float, Float) -> Unit,
) {
    val currentOnHueChange by rememberUpdatedState(onHueChange)
    val currentOnSaturationValueChange by rememberUpdatedState(onSaturationValueChange)
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .clip(RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    trackColorDrag { position, canvas ->
                        val width = canvas.width.toFloat().coerceAtLeast(1f)
                        val height = canvas.height.toFloat().coerceAtLeast(1f)
                        currentOnSaturationValueChange(
                            (position.x / width).coerceIn(0f, 1f),
                            (1f - position.y / height).coerceIn(0f, 1f),
                        )
                    }
                }
                .drawBehind {
                    val pure = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                    drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val marker = Offset(
                        size.width * saturation.coerceIn(0f, 1f),
                        size.height * (1f - value.coerceIn(0f, 1f)),
                    )
                    drawCircle(Color.Black.copy(alpha = 0.35f), 8.5.dp.toPx(), marker, style = Stroke(1.dp.toPx()))
                    drawCircle(Color.White, 7.dp.toPx(), marker, style = Stroke(2.dp.toPx()))
                },
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .clip(RoundedCornerShape(50))
                .pointerInput(Unit) {
                    trackColorDrag { position, canvas ->
                        val width = canvas.width.toFloat().coerceAtLeast(1f)
                        currentOnHueChange((position.x / width).coerceIn(0f, 1f) * 360f)
                    }
                }
                .drawBehind {
                    drawRect(Brush.horizontalGradient(hueGradient))
                    val x = size.width * (hue.coerceIn(0f, 360f) / 360f)
                    val center = Offset(x, size.height / 2f)
                    drawCircle(Color.Black.copy(alpha = 0.25f), 7.dp.toPx(), center, style = Stroke(1.dp.toPx()))
                    drawCircle(Color.White, 6.dp.toPx(), center)
                },
        )
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ColorSwatchDot(
    color: Long,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val interaction = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(color.toInt()))
            .then(
                if (selected) {
                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), CircleShape)
                } else {
                    Modifier
                }
            )
            .then(interaction),
    )
}

@Composable
private fun ColorSwatchRows(
    colors: List<Long>,
    selected: Long?,
    columns: Int = 6,
    onPick: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        colors.chunked(columns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { color ->
                    ColorSwatchDot(
                        color = color,
                        selected = selected == color,
                        onClick = { onPick(color) },
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f),
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SavedColorsSection(
    savedColors: List<Long>,
    currentColor: Long?,
    onApply: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onSaveCurrent: (Long) -> Unit,
) {
    val saved = savedColors.filter { it != 0L }.distinct().take(MAX_SAVED_BUBBLE_COLORS)
    val alreadySaved = currentColor != null && currentColor in saved
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "已保存颜色",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { currentColor?.let(onSaveCurrent) },
                enabled = currentColor != null && !alreadySaved,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(
                    text = if (alreadySaved) "已保存" else "保存当前色",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        val slots: List<Long?> = saved + List(MAX_SAVED_BUBBLE_COLORS - saved.size) { null }
        slots.chunked(6).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { color ->
                    if (color != null) {
                        ColorSwatchDot(
                            color = color,
                            selected = currentColor == color,
                            onClick = { onApply(color) },
                            onLongClick = { onRemove(color) },
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                        )
                    } else {
                        Spacer(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                        )
                    }
                }
            }
        }
        if (saved.isNotEmpty()) {
            Text(
                text = "长按已保存的圆点可删除",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
private fun InputBarInlineColorPicker(
    initial: Long,
    resetKey: String,
    savedColors: List<Long>,
    onSavedColorsChange: (List<Long>) -> Unit,
    onColorChange: (Long) -> Unit,
) {
    val picker = remember(resetKey) { ColorPickerState(initial) }
    val currentOnColorChange by rememberUpdatedState(onColorChange)
    val currentOnSavedColorsChange by rememberUpdatedState(onSavedColorsChange)
    val parsed = parseBubbleColorHex(picker.hex)
    val previewColor = parsed?.let { Color(it.toInt()) } ?: Color(initial.toInt())

    LaunchedEffect(initial) {
        if (picker.hsvColor() != initial) picker.syncFromColor(initial)
    }

    fun saveCurrentColor(color: Long) {
        val opaque = 0xFF000000L or (color and 0xFFFFFFL)
        val next = (listOf(opaque) + savedColors.filterNot { it == opaque })
            .distinct()
            .take(MAX_SAVED_BUBBLE_COLORS)
        currentOnSavedColorsChange(next)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(previewColor)
                    .clickable { picker.expanded = !picker.expanded },
            )
            Spacer(Modifier.width(10.dp))
            OutlinedTextField(
                value = picker.hex,
                onValueChange = { input ->
                    if (input.length <= 7) {
                        picker.updateHex(input)?.let { currentOnColorChange(it) }
                    }
                },
                modifier = Modifier.weight(1f),
                label = { Text("色号 #RRGGBB") },
                singleLine = true,
                isError = parsed == null,
            )
        }
        if (picker.expanded) {
            HsvColorPicker(
                hue = picker.hue,
                saturation = picker.saturation,
                value = picker.value,
                onHueChange = { hue ->
                    picker.hue = hue
                    currentOnColorChange(picker.emitHsv())
                },
                onSaturationValueChange = { saturation, value ->
                    picker.saturation = saturation
                    picker.value = value
                    currentOnColorChange(picker.emitHsv())
                },
            )
        }
        if (parsed == null) {
            Text(
                text = "请输入 6 位色号，例如 #FCE5EB",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        SavedColorsSection(
            savedColors = savedColors,
            currentColor = parsed,
            onApply = { color ->
                picker.syncFromColor(color)
                currentOnColorChange(color)
            },
            onRemove = { color -> currentOnSavedColorsChange(savedColors.filterNot { it == color }) },
            onSaveCurrent = ::saveCurrentColor,
        )
        Text("常用颜色", style = MaterialTheme.typography.labelMedium)
        ColorSwatchRows(
            colors = bubbleSwatches,
            selected = parsed,
            onPick = { color ->
                picker.syncFromColor(color)
                currentOnColorChange(color)
            },
        )
    }
}

@Composable
private fun BubbleStyleSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
        )
    }
}

@Composable
private fun BubbleColorDialog(
    target: BubbleColorTarget,
    initial: Long,
    savedColors: List<Long>,
    onSavedColorsChange: (List<Long>) -> Unit,
    onPreview: (Long) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val picker = remember(target) {
        ColorPickerState(if (initial == 0L) PICKER_FALLBACK_COLOR else initial)
    }
    var none by remember(target) { mutableStateOf(target.canBeNone && initial == 0L) }
    val parsed = if (none) null else parseBubbleColorHex(picker.hex)
    val previewColor = if (none) Color.Transparent else parsed?.let { Color(it.toInt()) } ?: Color.Transparent

    fun saveCurrentColor(color: Long) {
        val opaque = 0xFF000000L or (color and 0xFFFFFFL)
        val next = (listOf(opaque) + savedColors.filterNot { it == opaque })
            .distinct()
            .take(MAX_SAVED_BUBBLE_COLORS)
        onSavedColorsChange(next)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(target.title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = target.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(previewColor)
                            .clickable { picker.expanded = !picker.expanded }
                    )
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = picker.hex,
                        onValueChange = { input ->
                            if (input.length <= 7) {
                                none = false
                                picker.updateHex(input)?.let(onPreview)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text("色号 #RRGGBB") },
                        singleLine = true,
                        isError = !none && parsed == null,
                    )
                }
                if (!none && parsed == null) {
                    Text(
                        text = "请输入 6 位色号，例如 #FCE5EB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (picker.expanded) {
                    HsvColorPicker(
                        hue = picker.hue,
                        saturation = picker.saturation,
                        value = picker.value,
                        onHueChange = { hue ->
                            none = false
                            picker.hue = hue
                            onPreview(picker.emitHsv())
                        },
                        onSaturationValueChange = { saturation, value ->
                            none = false
                            picker.saturation = saturation
                            picker.value = value
                            onPreview(picker.emitHsv())
                        },
                    )
                }
                SavedColorsSection(
                    savedColors = savedColors,
                    currentColor = parsed,
                    onApply = { color ->
                        picker.syncFromColor(color)
                        none = false
                        onPreview(color)
                    },
                    onRemove = { color -> onSavedColorsChange(savedColors.filterNot { it == color }) },
                    onSaveCurrent = ::saveCurrentColor,
                )
                Text("常用颜色", style = MaterialTheme.typography.labelMedium)
                ColorSwatchRows(
                    colors = bubbleSwatches,
                    selected = parsed,
                    onPick = { color ->
                        picker.syncFromColor(color)
                        none = false
                        onPreview(color)
                    },
                )
                if (target.canBeNone) {
                    OutlinedButton(
                        onClick = {
                            none = true
                            onPreview(0L)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (none) "已选择：无边框" else "设为无边框")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (none) onConfirm(0L) else parsed?.let(onConfirm)
                },
                enabled = none || parsed != null,
            ) {
                Text("使用这个颜色")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
private fun BubblePresetSaveDialog(
    initialName: String,
    updating: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initialName, updating) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (updating) "更新气泡预设" else "保存气泡预设") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "保存当前的颜色、边框、圆角和贴纸，之后从配色预设里一键切换。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 24) name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("预设名字") },
                    placeholder = { Text("例如：草莓牛奶") },
                    singleLine = true,
                    isError = name.isBlank(),
                )
                if (name.isBlank()) {
                    Text(
                        text = "先给这个预设起个名字",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
internal fun CustomBubblePresetDeleteDialog(
    preset: BubblePreset,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除自定义预设") },
        text = {
            Text(
            text = "删除「${preset.name}」？当前气泡颜色不会改变，只是不再作为预设显示。".withUiMood(warning = true),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Start,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
