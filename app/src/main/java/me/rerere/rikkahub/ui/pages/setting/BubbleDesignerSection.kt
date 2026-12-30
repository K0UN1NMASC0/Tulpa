package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dokar.sonner.ToastType
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.data.model.BubbleColorConfig
import me.rerere.rikkahub.data.model.BubblePreset
import me.rerere.rikkahub.data.model.bubbleColorToHex
import me.rerere.rikkahub.data.model.parseBubbleColorHex
import me.rerere.rikkahub.data.model.showBubbleWings
import me.rerere.rikkahub.data.model.toBubblePreset
import me.rerere.rikkahub.ui.components.ai.TablerIcons
import me.rerere.rikkahub.ui.context.LocalToaster
import java.util.UUID
import kotlin.math.roundToInt

private enum class BubbleColorTarget(val title: String, val hint: String) {
    USER_BUBBLE("我的气泡底色", "点色块或输入色号，预览会立刻更新。"),
    USER_TEXT("我的文字颜色", "点色块或输入色号，预览会立刻更新。"),
    AI_BUBBLE("TA 的气泡底色", "点色块或输入色号，预览会立刻更新。"),
    AI_TEXT("TA 的原文颜色", "译文会自动用这个颜色再浅一点。"),
    BORDER("气泡边框", "边框固定 1dp；可以选颜色，也可以设为无边框。"),
    ;

    val canBeNone: Boolean get() = this == BORDER
}

private fun BubbleColorConfig.colorValue(target: BubbleColorTarget): Long = when (target) {
    BubbleColorTarget.USER_BUBBLE -> userBubbleColor
    BubbleColorTarget.USER_TEXT -> userTextColor
    BubbleColorTarget.AI_BUBBLE -> aiBubbleColor
    BubbleColorTarget.AI_TEXT -> aiTextColor
    BubbleColorTarget.BORDER -> borderColor
}

private fun BubbleColorConfig.withColorValue(target: BubbleColorTarget, value: Long): BubbleColorConfig = when (target) {
    BubbleColorTarget.USER_BUBBLE -> copy(userBubbleColor = value)
    BubbleColorTarget.USER_TEXT -> copy(userTextColor = value)
    BubbleColorTarget.AI_BUBBLE -> copy(aiBubbleColor = value)
    BubbleColorTarget.AI_TEXT -> copy(aiTextColor = value)
    BubbleColorTarget.BORDER -> copy(borderColor = value)
}

private val bubbleSwatches = listOf(
    0xFFFFFFFFL, 0xFFFFF8F1L, 0xFFFFF0F4L, 0xFFFCE5EBL, 0xFFF5D6E0L, 0xFFEEC7D4L,
    0xFFE7C9CFL, 0xFFDDAEBFL, 0xFFC98FA4L, 0xFFA36779L, 0xFF8C4C60L, 0xFF6E3A4EL,
    0xFFFFF6D8L, 0xFFFFE7B4L, 0xFFF6D5FFL, 0xFFE8DEFFL, 0xFFD4F5E9L, 0xFFDCEEFBL,
    0xFFB7C7E1L, 0xFF9BAEC8L, 0xFF4A5568L, 0xFF2D2D2DL, 0xFF1A1A1AL, 0xFF000000L,
)

/**
 * 「美化 → 气泡配色」预设条下面的原生编辑器。
 * 所有样式改动都会直接写进 displaySetting，所以上方的预设条、下面的预览和聊天界面使用同一份数据。
 */
@Composable
internal fun BubbleDesignerSection(
    displaySetting: DisplaySetting,
    onDisplaySettingChange: (DisplaySetting) -> Unit,
    modifier: Modifier = Modifier,
) {
    val config = displaySetting.bubbleColorConfig
    val customPresets = displaySetting.customBubblePresets
    val customIds = customPresets.mapTo(mutableSetOf()) { it.id }
    var editingTarget by remember { mutableStateOf<BubbleColorTarget?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    val toaster = LocalToaster.current

    fun updateConfig(newConfig: BubbleColorConfig) {
        onDisplaySettingChange(displaySetting.copy(bubbleColorConfig = newConfig))
    }

    fun updateBubbleStyle(transform: (BubbleColorConfig) -> BubbleColorConfig) {
        val changed = transform(config)
        if (changed == config) return
        val presetId = if (config.presetId in customIds) config.presetId else BubbleColorConfig.CUSTOM_PRESET_ID
        updateConfig(changed.copy(presetId = presetId, enabled = true))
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
                        text = "直接调颜色、边框和圆角；每次改动都会自动保存。",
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

            BubbleLivePreview(displaySetting = displaySetting)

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

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("显示 TA 的气泡", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "对应「显示助手气泡」；关闭后 TA 的回复只显示文字，不画底色。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = displaySetting.showAssistantBubble,
                    onCheckedChange = {
                        onDisplaySettingChange(displaySetting.copy(showAssistantBubble = it))
                    },
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Text(
                text = "我的气泡",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BubbleColorRow("气泡底色", config.userBubbleColor) { editingTarget = BubbleColorTarget.USER_BUBBLE }
                BubbleColorRow("文字颜色", config.userTextColor) { editingTarget = BubbleColorTarget.USER_TEXT }
            }

            Text(
                text = "TA 的气泡",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BubbleColorRow("气泡底色", config.aiBubbleColor) { editingTarget = BubbleColorTarget.AI_BUBBLE }
                BubbleColorRow("原文颜色", config.aiTextColor) { editingTarget = BubbleColorTarget.AI_TEXT }
                BubbleColorRow(
                    label = "边框",
                    value = config.borderColor,
                    noneLabel = "无边框",
                    onClick = { editingTarget = BubbleColorTarget.BORDER },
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
                        toaster.show("已恢复 Tulpa Pink", type = ToastType.Success)
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("恢复 Tulpa Pink")
                }
            }

            Text(
                text = "预设只记住颜色、边框和圆角；不透明度是显示设置，会单独保留。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    editingTarget?.let { target ->
        BubbleColorDialog(
            target = target,
            initial = config.colorValue(target),
            onDismiss = { editingTarget = null },
            onConfirm = { value ->
                updateBubbleStyle { it.withColorValue(target, value) }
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
                val saved = config.toBubblePreset(id, trimmed)
                val nextPresets = customPresets.filterNot { it.id == id } + saved
                onDisplaySettingChange(
                    displaySetting.copy(
                        customBubblePresets = nextPresets,
                        bubbleColorConfig = config.copy(presetId = id, enabled = true, cornerRadius = config.cornerRadius.coerceIn(0, 28)),
                    )
                )
                showSaveDialog = false
                toaster.show("已保存气泡预设「$trimmed」", type = ToastType.Success)
            },
        )
    }
}

/**
 * 预览按 ChatMessage 的气泡绘制规则画两个示例气泡：同一份颜色、透明度、圆角、边框和翅膀开关。
 * 背景跟当前主题走，不硬编码浅粉色。
 */
@Composable
private fun BubbleLivePreview(displaySetting: DisplaySetting, modifier: Modifier = Modifier) {
    val config = displaySetting.bubbleColorConfig
    val colors = MaterialTheme.colorScheme
    val opacity = displaySetting.bubbleOpacity.coerceIn(0f, 1f)
    val scale = displaySetting.fontSizeRatio.coerceIn(0.8f, 1.4f)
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
    val userTextColor = if (config.enabled) Color(config.userTextColor.toInt()) else colors.onSurface
    val aiTextColor = if (config.enabled) Color(config.aiTextColor.toInt()) else colors.onSurface
    val translationColor = aiTextColor.copy(alpha = 0.78f)
    val border = if (config.enabled && config.borderColor != 0L) {
        BorderStroke(1.dp, Color(config.borderColor.toInt()))
    } else {
        null
    }
    val shape = RoundedCornerShape(
        (if (config.enabled) config.cornerRadius.coerceIn(0, 28) else 16).dp
    )
    val showWing = config.showBubbleWings
    val bodyStyle = TextStyle(
        fontSize = (15f * scale).sp,
        lineHeight = (23f * scale).sp,
        color = aiTextColor,
    )
    val translationStyle = TextStyle(
        fontSize = (13.5f * scale).sp,
        lineHeight = (20f * scale).sp,
        color = translationColor,
    )
    val aiSample = "おかえりなさい。今日はどんな一日だった？"
    val translationSample = "欢迎回来。今天过得怎么样？"
    val userSample = "我回来了。今天的风很舒服。"

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    listOf(colors.surfaceContainerLowest, colors.primaryContainer.copy(alpha = 0.22f))
                )
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "预 览",
                modifier = Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                letterSpacing = 2.sp,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    modifier = Modifier.size(28.dp),
                    shape = CircleShape,
                    color = colors.secondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "TA",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSecondaryContainer,
                        )
                    }
                }

                val aiContent: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(text = aiSample, style = bodyStyle)
                        HorizontalDivider(
                            color = translationColor.copy(alpha = 0.28f),
                            thickness = 1.dp,
                        )
                        Text(text = translationSample, style = translationStyle)
                    }
                }

                Box(modifier = Modifier.weight(1f, fill = false)) {
                    if (displaySetting.showAssistantBubble) {
                        WingedPreviewBubble(
                            wingRes = R.drawable.bubble_wing_white,
                            alignment = Alignment.TopStart,
                            xOffset = (-8).dp,
                            showWing = showWing,
                        ) {
                            Surface(
                                shape = shape,
                                color = aiBubbleColor,
                                border = border,
                            ) {
                                aiContent()
                            }
                        }
                    } else {
                        aiContent()
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                WingedPreviewBubble(
                    wingRes = R.drawable.bubble_wing_pink,
                    alignment = Alignment.TopEnd,
                    xOffset = 8.dp,
                    showWing = showWing,
                ) {
                    Surface(
                        shape = shape,
                        color = userBubbleColor,
                        border = border,
                    ) {
                        Text(
                            text = userSample,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            style = bodyStyle.copy(color = userTextColor),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WingedPreviewBubble(
    wingRes: Int,
    alignment: Alignment,
    xOffset: Dp,
    showWing: Boolean,
    content: @Composable () -> Unit,
) {
    Box {
        content()
        if (showWing) {
            Box(modifier = Modifier.matchParentSize()) {
                Image(
                    painter = painterResource(wingRes),
                    contentDescription = null,
                    modifier = Modifier
                        .align(alignment)
                        .offset(x = xOffset, y = (-14).dp)
                        .size(28.dp),
                )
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
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var none by remember(target, initial) { mutableStateOf(target.canBeNone && initial == 0L) }
    var hex by remember(target, initial) {
        mutableStateOf(if (initial == 0L) "#F4CFDB" else bubbleColorToHex(initial))
    }
    val parsed = if (none) 0L else parseBubbleColorHex(hex)
    val previewColor = parsed?.let { Color(it.toInt()) } ?: Color.Transparent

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
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    )
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = hex,
                        onValueChange = { input ->
                            if (input.length <= 7) {
                                hex = input.uppercase()
                                none = false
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
                Text("常用颜色", style = MaterialTheme.typography.labelMedium)
                bubbleSwatches.chunked(6).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        row.forEach { color ->
                            val selected = !none && parsed == color
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(CircleShape)
                                    .background(Color(color.toInt()))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        hex = bubbleColorToHex(color)
                                        none = false
                                    }
                            )
                        }
                        repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (target.canBeNone) {
                    OutlinedButton(
                        onClick = { none = true },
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
                    text = "保存当前的颜色、边框和圆角，之后从配色预设里一键切换。",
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
                text = "删除「${preset.name}」？当前气泡颜色不会改变，只是不再作为预设显示。",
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
