package me.rerere.rikkahub.ui.pages.chat

import me.rerere.rikkahub.ui.context.showMood
import me.rerere.rikkahub.ui.context.withUiMood

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dokar.sonner.ToastType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.effectiveDrawerAppearance
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.model.DrawerAppearance
import me.rerere.rikkahub.data.model.DrawerAppearancePreset
import me.rerere.rikkahub.data.model.DrawerSticker
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.rikkahub.ui.components.ui.rememberGalleryImagePicker
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.hooks.EditStateContent
import me.rerere.rikkahub.ui.hooks.useEditState
import me.rerere.rikkahub.ui.pages.setting.SettingVM
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.DrawerAssetImportResult
import me.rerere.rikkahub.utils.DrawerAssetStorage
import org.koin.androidx.compose.koinViewModel
import java.util.Locale
import java.util.UUID

private enum class DrawerColorField(val title: String) {
    BACKGROUND("卡片背景色"),
    TEXT("文字颜色"),
    BORDER("边框颜色"),
}

private enum class DrawerPreviewMode(val label: String) {
    LIVING("客厅"),
    BEDROOM("卧室"),
}

private fun DrawerAppearance.colorFor(field: DrawerColorField, dark: Boolean): Long? = if (dark) when (field) {
    DrawerColorField.BACKGROUND -> darkBackgroundColor
    DrawerColorField.TEXT -> darkTextColor
    DrawerColorField.BORDER -> darkBorderColor
} else when (field) {
    DrawerColorField.BACKGROUND -> backgroundColor
    DrawerColorField.TEXT -> textColor
    DrawerColorField.BORDER -> borderColor
}

private fun DrawerAppearance.withColorFor(field: DrawerColorField, color: Long?, dark: Boolean): DrawerAppearance = if (dark) when (field) {
    DrawerColorField.BACKGROUND -> copy(darkBackgroundColor = color)
    DrawerColorField.TEXT -> copy(darkTextColor = color)
    DrawerColorField.BORDER -> copy(darkBorderColor = color)
} else when (field) {
    DrawerColorField.BACKGROUND -> copy(backgroundColor = color)
    DrawerColorField.TEXT -> copy(textColor = color)
    DrawerColorField.BORDER -> copy(borderColor = color)
}

private val DrawerSwatchColors = listOf(
    0xFFFFF9F7, 0xFFFFF0F5, 0xFFFCEAF1, 0xFFF6E7F7,
    0xFFEEF4F8, 0xFFF5F1E8, 0xFF3B2532, 0xFF5D3D4A,
    0xFFA87586, 0xFFE7B4C6, 0xFF8C4561, 0xFF6E4A54,
).map { it.toLong() }

private val BuiltInDrawerPresets = listOf(
    DrawerAppearancePreset(
        id = DrawerAppearance.DEFAULT_PRESET_ID,
        name = "奶白瓷盘",
        appearance = DrawerAppearance(
            backgroundColor = 0xFFFFFAF6,
            textColor = 0xFF6E4A54,
            borderColor = 0xFFF0DCD8,
            darkBackgroundColor = 0xFF241722,
            darkTextColor = 0xFFF7E6EE,
            darkBorderColor = 0x47F0B2C8,
            borderWidthDp = 1f,
            cornerRadiusDp = 24f,
        ),
    ),
    DrawerAppearancePreset(
        id = "drawer_builtin_berry",
        name = "甜莓奶霜",
        appearance = DrawerAppearance(
            backgroundColor = 0xFFFFF1F6,
            textColor = 0xFF6E4A54,
            borderColor = 0xFFF2C4D5,
            darkBackgroundColor = 0xFF2C1928,
            darkTextColor = 0xFFFBE3EC,
            darkBorderColor = 0x61FFC6DA,
            borderWidthDp = 1f,
            cornerRadiusDp = 26f,
            presetId = "drawer_builtin_berry",
        ),
    ),
    DrawerAppearancePreset(
        id = "drawer_builtin_night",
        name = "夜雾玫瑰",
        appearance = DrawerAppearance(
            backgroundColor = 0xFFF5ECF4,
            textColor = 0xFF5D3D4A,
            borderColor = 0xFFE4B8D1,
            darkBackgroundColor = 0xFF2B1C2A,
            darkTextColor = 0xFFF7E6EE,
            darkBorderColor = 0x66E3B0C5,
            borderWidthDp = 1f,
            cornerRadiusDp = 24f,
            presetId = "drawer_builtin_night",
        ),
    ),
    DrawerAppearancePreset(
        id = "drawer_builtin_peach",
        name = "蜜桃乌龙",
        appearance = DrawerAppearance(
            backgroundColor = 0xFFFFF2E8,
            textColor = 0xFF6F4A42,
            borderColor = 0xFFF5D0B8,
            darkBackgroundColor = 0xFF2D1E28,
            darkTextColor = 0xFFFBE9DF,
            darkBorderColor = 0x66F3C9B2,
            borderWidthDp = 1f,
            cornerRadiusDp = 22f,
            presetId = "drawer_builtin_peach",
        ),
    ),
    DrawerAppearancePreset(
        id = "drawer_builtin_moon",
        name = "海盐月光",
        appearance = DrawerAppearance(
            backgroundColor = 0xFFF3F6FB,
            textColor = 0xFF4E596A,
            borderColor = 0xFFCBD7E7,
            darkBackgroundColor = 0xFF1E2230,
            darkTextColor = 0xFFE9EDF7,
            darkBorderColor = 0x66C7D8F0,
            borderWidthDp = 1f,
            cornerRadiusDp = 22f,
            presetId = "drawer_builtin_moon",
        ),
    ),
)

@Composable
fun DrawerAppearancePage(vm: SettingVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val displaySetting = settings.displaySetting
    val savedAppearance = remember(displaySetting.drawerAppearance) {
        displaySetting.effectiveDrawerAppearance().normalized()
    }
    var appearance by remember { mutableStateOf(savedAppearance) }
    var previewMode by remember { mutableStateOf(DrawerPreviewMode.LIVING) }
    var selectedStickerId by remember { mutableStateOf<String?>(null) }
    var colorField by remember { mutableStateOf<DrawerColorField?>(null) }
    var showSavePreset by remember { mutableStateOf(false) }
    var pendingPresetDelete by remember { mutableStateOf<DrawerAppearancePreset?>(null) }
    var showExitConfirm by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val navController = LocalNavController.current
    val scope = rememberCoroutineScope()
    val latestAppearance by rememberUpdatedState(appearance)
    val latestDisplaySetting by rememberUpdatedState(displaySetting)
    val latestSettings by rememberUpdatedState(settings)
    val latestSavedAppearance by rememberUpdatedState(savedAppearance)
    val hasUnsavedChanges = appearance != savedAppearance
    val isDarkPreview = previewMode == DrawerPreviewMode.BEDROOM
    val activeStickers = appearance.stickersFor(isDarkPreview)

    fun updateAppearance(next: DrawerAppearance) {
        val normalized = next.normalized()
        appearance = normalized
        if (selectedStickerId != null &&
            normalized.stickers.none { it.id == selectedStickerId } &&
            normalized.darkStickers.none { it.id == selectedStickerId }
        ) {
            selectedStickerId = null
        }
    }

    fun editAppearance(next: DrawerAppearance) {
        updateAppearance(next.copy(presetId = DrawerAppearance.CUSTOM_PRESET_ID))
    }

    fun applyPreset(preset: DrawerAppearancePreset) {
        selectedStickerId = null
        updateAppearance(preset.appearance.copy(presetId = preset.id))
        toaster.showMood("已应用预设「${preset.name}」", type = ToastType.Success)
    }

    fun saveAppearance(exitAfterSave: Boolean = false) {
        val saved = latestAppearance.normalized()
        val nextDisplay = latestSettings.displaySetting.copy(drawerAppearance = saved)
        appearance = saved
        vm.updateSettings(latestSettings.copy(displaySetting = nextDisplay))
        showExitConfirm = false
        toaster.showMood("侧栏卡片已保存", type = ToastType.Success)
        if (exitAfterSave) navController.popBackStack()
    }

    fun requestExit() {
        if (hasUnsavedChanges) {
            showExitConfirm = true
        } else {
            navController.popBackStack()
        }
    }

    BackHandler(enabled = hasUnsavedChanges) {
        showExitConfirm = true
    }

    val assistant = settings.getCurrentAssistant()
    val nicknameEditState = useEditState<String> { newNickname ->
        vm.updateSettings(
            latestSettings.copy(
                displaySetting = latestSettings.displaySetting.copy(userNickname = newNickname)
            )
        )
    }

    val backgroundPicker = rememberGalleryImagePicker { uri ->
        if (uri == null) return@rememberGalleryImagePicker
        scope.launch {
            when (val result = DrawerAssetStorage.importImage(context, uri)) {
                is DrawerAssetImportResult.Success -> {
                    editAppearance(latestAppearance.copy(backgroundImage = result.imagePath))
                    toaster.showMood("已更换卡片背景", type = ToastType.Success)
                }

                is DrawerAssetImportResult.Failure -> toaster.showMood(result.message, type = ToastType.Warning)
            }
        }
    }

    val stickerPicker = rememberGalleryImagePicker { uri ->
        if (uri == null) return@rememberGalleryImagePicker
        scope.launch {
            when (val result = DrawerAssetStorage.importImage(context, uri)) {
                is DrawerAssetImportResult.Success -> {
                    val aspect = withContext(Dispatchers.IO) { imageAspect(result.imagePath) }
                    val current = latestAppearance
                    val dark = previewMode == DrawerPreviewMode.BEDROOM
                    val currentStickers = current.stickersFor(dark)
                    val index = currentStickers.size
                    val sticker = DrawerSticker(
                        id = "sticker_${UUID.randomUUID()}",
                        imagePath = result.imagePath,
                        xFraction = (0.79f - (index % 3) * 0.08f).coerceIn(0.15f, 0.85f),
                        yFraction = (0.18f + (index % 4) * 0.08f).coerceIn(0.12f, 0.8f),
                        sizeFraction = 0.25f,
                        aspectRatio = aspect,
                    )
                    selectedStickerId = sticker.id
                    editAppearance(current.withStickersFor(dark, currentStickers + sticker))
                    toaster.showMood("已添加贴纸，可在预览里拖动", type = ToastType.Success)
                }
                is DrawerAssetImportResult.Failure -> toaster.showMood(result.message, type = ToastType.Warning)
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val exported = latestAppearance
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val text = DrawerAppearanceTransferCodec.encode(context, exported)
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入所选文件")
                }
            }
            toaster.showMood(
                if (result.isSuccess) "已导出卡片预设（不含头像、昵称）" else "导出失败：${result.exceptionOrNull()?.message ?: "无法写入"}",
                type = if (result.isSuccess) ToastType.Success else ToastType.Warning,
            )
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("无法读取所选文件")
                }
            }.getOrNull()
            if (text == null) {
                toaster.showMood("导入失败：无法读取文件", type = ToastType.Warning)
                return@launch
            }
            DrawerAppearanceTransferCodec.decode(context, text)
                .onSuccess { imported ->
                    selectedStickerId = null
                    updateAppearance(imported)
                    toaster.showMood("已导入卡片预设，仅替换卡片样式", type = ToastType.Success)
                }
                .onFailure {
                    toaster.showMood("导入失败：${it.message ?: "格式不正确"}", type = ToastType.Warning)
                }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("绘制工坊") },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = { requestExit() },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(HugeIcons.ArrowLeft01, contentDescription = "返回")
                    }
                },
                actions = {
                    if (hasUnsavedChanges) {
                        TextButton(onClick = { saveAppearance() }) { Text("保存") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
            ) {
                Button(
                    onClick = { saveAppearance(exitAfterSave = true) },
                    enabled = hasUnsavedChanges,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(if (hasUnsavedChanges) "保存并返回" else "已保存")
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DrawerPreviewMode.entries.forEach { mode ->
                                val active = previewMode == mode
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = if (active) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) Color.Transparent
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            selectedStickerId = null
                                            previewMode = mode
                                        },
                                ) {
                                    Text(
                                        mode.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val previewWidth = if (maxWidth > 380.dp) 360.dp else maxWidth
                            DrawerProfilePreview(
                                assistantName = assistant.name.ifBlank { "Koun" },
                                assistantAvatar = assistant.avatar,
                                userName = displaySetting.userNickname.ifBlank { stringResource(R.string.user_default_name) },
                                userAvatar = displaySetting.userAvatar,
                                anniversaryDate = settings.anniversaryDate,
                                onAnniversarySet = { date -> vm.updateSettings(latestSettings.copy(anniversaryDate = date)) },
                                appearance = appearance,
                                modifier = Modifier.width(previewWidth),
                                editable = true,
                                dark = previewMode == DrawerPreviewMode.BEDROOM,
                                onUpdateUserAvatar = { newAvatar ->
                                    val updatedDisplay = latestSettings.displaySetting.copy(userAvatar = newAvatar)
                                    vm.updateSettings(latestSettings.copy(displaySetting = updatedDisplay))
                                },
                                onUpdateAssistantAvatar = { newAvatar ->
                                    val currentAssistant = latestSettings.getCurrentAssistant()
                                    vm.updateSettings(
                                        latestSettings.copy(
                                            assistants = latestSettings.assistants.map {
                                                if (it.id == currentAssistant.id) it.copy(avatar = newAvatar) else it
                                            }
                                        )
                                    )
                                },
                                onEditNickname = { nicknameEditState.open(latestSettings.displaySetting.userNickname) },
                                selectedStickerId = selectedStickerId,
                                onSelectSticker = { selectedStickerId = it },
                                onStickerChange = { sticker ->
                                    val current = latestAppearance
                                    val dark = previewMode == DrawerPreviewMode.BEDROOM
                                    editAppearance(
                                        current.withStickersFor(
                                            dark,
                                            current.stickersFor(dark).map {
                                                if (it.id == sticker.id) sticker.normalized() else it
                                            },
                                        )
                                    )
                                },
                            )
                        }
                        Text(
                            "点预览里的元素可编辑 · 拖贴纸调整位置",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    DrawerSectionCard(
                        title = "外观预设",
                        subtitle = "选一套配色开始编辑；改动先留在草稿里，点保存后才会应用。",
                    ) {
                        val presets = BuiltInDrawerPresets + displaySetting.customDrawerAppearances
                        val customIds = displaySetting.customDrawerAppearances.mapTo(mutableSetOf()) { it.id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            presets.forEach { preset ->
                                DrawerPresetChip(
                                    preset = preset,
                                    selected = appearance.presetId == preset.id,
                                    canDelete = preset.id in customIds,
                                    onSelect = { applyPreset(preset) },
                                    onDelete = { pendingPresetDelete = preset },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(onClick = { showSavePreset = true }) { Text("保存为预设") }
                            OutlinedButton(onClick = { applyPreset(BuiltInDrawerPresets.first()) }) { Text("恢复默认") }
                        }
                        Text(
                            "保存为预设会保存当前草稿（含两套贴纸）；应用预设后还需点「保存」才会写入侧栏。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(onClick = {
                                exportLauncher.launch("drawer-appearance.json")
                            }) { Text("导出卡片预设") }
                            OutlinedButton(onClick = {
                                importLauncher.launch(arrayOf("application/json", "text/plain"))
                            }) { Text("导入卡片预设") }
                        }
                        Text(
                            "导出只带卡片自己的背景与贴纸，不含头像、昵称或聊天内容。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    DrawerSectionCard(
                        title = "背景图",
                        subtitle = if (appearance.backgroundImage.isNotBlank()) "当前：自定义背景图" else "当前：默认底色",
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { backgroundPicker() }) { Text("选择背景图") }
                            if (appearance.backgroundImage.isNotBlank()) {
                                OutlinedButton(onClick = {
                                    editAppearance(latestAppearance.copy(backgroundImage = ""))
                                }) { Text("移除背景") }
                            }
                        }
                        Text(
                            "支持 PNG / JPG / WebP / GIF，图片会复制到应用私有目录，重启后仍保留。客厅和卧室共用同一张背景图；贴纸分别设置。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    DrawerSectionCard(title = "颜色与描边") {
                        val isBedroom = previewMode == DrawerPreviewMode.BEDROOM
                        DrawerColorRow(
                            "卡片背景色",
                            appearance.colorFor(DrawerColorField.BACKGROUND, isBedroom),
                        ) { colorField = DrawerColorField.BACKGROUND }
                        DrawerColorRow(
                            "文字颜色",
                            appearance.colorFor(DrawerColorField.TEXT, isBedroom),
                        ) { colorField = DrawerColorField.TEXT }
                        DrawerColorRow(
                            "边框颜色",
                            appearance.colorFor(DrawerColorField.BORDER, isBedroom),
                            onClick = {
                                colorField = DrawerColorField.BORDER
                                if (appearance.borderWidthDp == 0f) {
                                    editAppearance(latestAppearance.copy(borderWidthDp = 1f))
                                }
                            },
                        )
                        DrawerSliderRow(
                            label = "描边宽度",
                            valueText = "${"%.1f".format(Locale.ROOT, appearance.borderWidthDp)} dp",
                            value = appearance.borderWidthDp,
                            range = 0f..6f,
                            onValueChange = { editAppearance(latestAppearance.copy(borderWidthDp = it)) },
                        )
                    }
                }
                item {
                    DrawerSectionCard(title = "形状与透明感") {
                        DrawerSliderRow(
                            label = "圆角",
                            valueText = "${appearance.cornerRadiusDp.toInt()} dp",
                            value = appearance.cornerRadiusDp,
                            range = 0f..36f,
                            onValueChange = { editAppearance(latestAppearance.copy(cornerRadiusDp = it)) },
                        )
                        DrawerSliderRow(
                            label = "不透明度",
                            valueText = "${(appearance.opacity * 100).toInt()}%",
                            value = appearance.opacity,
                            range = 0.15f..1f,
                            onValueChange = { editAppearance(latestAppearance.copy(opacity = it)) },
                        )
                    }
                }
                item {
                    DrawerSectionCard(
                        title = "贴纸",
                        subtitle = "客厅和卧室各用一套贴纸，只编辑当前页签。点预览里的贴纸选中，单指拖动后可在这里调大小和旋转。",
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(onClick = { stickerPicker() }) { Text("＋ 添加贴纸") }
                            if (isDarkPreview) {
                                OutlinedButton(onClick = {
                                    // 只用“已保存”的客厅列表做深拷贝；未保存的客厅草稿不应泄漏进来。
                                    val copied = latestSavedAppearance.stickers.map { it.copy() }
                                    selectedStickerId = null
                                    editAppearance(latestAppearance.copy(darkStickers = copied))
                                    toaster.showMood("已沿用客厅贴纸", type = ToastType.Success)
                                }) { Text("沿用客厅贴纸") }
                            }
                            if (activeStickers.isNotEmpty()) {
                                OutlinedButton(onClick = {
                                    selectedStickerId = null
                                    editAppearance(latestAppearance.withStickersFor(isDarkPreview, emptyList()))
                                    toaster.showMood("已清除贴纸", type = ToastType.Success)
                                }) { Text("清除贴纸") }
                            }
                        }
                        if (activeStickers.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                activeStickers.forEachIndexed { index, sticker ->
                                    val selected = sticker.id == selectedStickerId
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { selectedStickerId = sticker.id },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                "贴纸 ${index + 1}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                if (selected) "已选中 · 调整中" else "点击选中",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                "还没有贴纸。添加后可以在预览中拖动摆放。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        activeStickers.firstOrNull { it.id == selectedStickerId }?.let { selected ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            )
                            Text("当前选中的贴纸", style = MaterialTheme.typography.titleSmall)
                            DrawerSliderRow(
                                label = "大小",
                                valueText = "${(selected.sizeFraction * 100).toInt()}% 卡宽",
                                value = selected.sizeFraction,
                                range = DrawerSticker.MIN_SIZE_FRACTION..DrawerSticker.MAX_SIZE_FRACTION,
                                onValueChange = { value ->
                                    editAppearance(
                                        latestAppearance.withStickersFor(
                                            isDarkPreview,
                                            latestAppearance.stickersFor(isDarkPreview).map {
                                                if (it.id == selected.id) it.copy(sizeFraction = value) else it
                                            },
                                        )
                                    )
                                },
                            )
                            DrawerSliderRow(
                                label = "旋转",
                                valueText = "${selected.rotation.toInt()}°",
                                value = selected.rotation,
                                range = 0f..360f,
                                onValueChange = { value ->
                                    editAppearance(
                                        latestAppearance.withStickersFor(
                                            isDarkPreview,
                                            latestAppearance.stickersFor(isDarkPreview).map {
                                                if (it.id == selected.id) it.copy(rotation = value) else it
                                            },
                                        )
                                    )
                                },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    editAppearance(
                                        latestAppearance.withStickersFor(
                                            isDarkPreview,
                                            latestAppearance.stickersFor(isDarkPreview).map {
                                                if (it.id == selected.id) {
                                                    it.copy(
                                                        xFraction = 0.5f,
                                                        yFraction = 0.5f,
                                                        sizeFraction = 0.28f,
                                                        rotation = 0f,
                                                    )
                                                } else it
                                            },
                                        )
                                    )
                                }) { Text("复位到居中") }
                                OutlinedButton(onClick = {
                                    selectedStickerId = null
                                    editAppearance(
                                        latestAppearance.withStickersFor(
                                            isDarkPreview,
                                            latestAppearance.stickersFor(isDarkPreview).filterNot { it.id == selected.id },
                                        )
                                    )
                                }) { Text("删除贴纸") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("还有没保存的修改") },
            text = { Text("要保存这次在卡片上做的改动吗？".withUiMood(warning = true)) },
            confirmButton = {
                TextButton(onClick = { saveAppearance(exitAfterSave = true) }) { Text("保存并离开") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showExitConfirm = false }) { Text("继续调整") }
                    TextButton(onClick = {
                        showExitConfirm = false
                        navController.popBackStack()
                    }) { Text("不保存离开") }
                }
            },
        )
    }
    colorField?.let { field ->
        DrawerColorEditDialog(
            field = field,
            current = appearance.colorFor(field, previewMode == DrawerPreviewMode.BEDROOM),
            onDismiss = { colorField = null },
            onPick = { color ->
                editAppearance(appearance.withColorFor(field, color, previewMode == DrawerPreviewMode.BEDROOM))
            },
        )
    }
    if (showSavePreset) {
        var presetName by remember {
            mutableStateOf("我的卡片 ${displaySetting.customDrawerAppearances.size + 1}")
        }
        AlertDialog(
            onDismissRequest = { showSavePreset = false },
            title = { Text("保存为预设") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("会保存当前草稿的卡片样式与两套贴纸，可以之后一键换回。")
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        singleLine = true,
                        label = { Text("预设名称") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = presetName.trim()
                        if (name.isEmpty()) {
                            toaster.showMood("先给预设起个名字", type = ToastType.Warning)
                            return@TextButton
                        }
                        val currentSetting = latestSettings.displaySetting
                        val old = currentSetting.customDrawerAppearances.firstOrNull { it.name == name }
                        val id = old?.id ?: "drawer_${UUID.randomUUID()}"
                        // 预设保存的是此刻正在编辑的草稿（含两套贴纸），但不替用户点“保存”，
                        // 也不会改写当前已经生效的侧栏样式。
                        val presetAppearance = latestAppearance.copy(presetId = id).normalized()
                        val preset = DrawerAppearancePreset(id = id, name = name, appearance = presetAppearance)
                        val nextPresets = if (old != null) {
                            currentSetting.customDrawerAppearances.map { if (it.id == id) preset else it }
                        } else {
                            currentSetting.customDrawerAppearances + preset
                        }
                        val nextDisplay = currentSetting.copy(customDrawerAppearances = nextPresets)
                        vm.updateSettings(latestSettings.copy(displaySetting = nextDisplay))
                        appearance = presetAppearance
                        showSavePreset = false
                        toaster.showMood(if (old != null) "已更新预设「$name」" else "已保存预设「$name」", type = ToastType.Success)
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePreset = false }) { Text("取消") }
            },
        )
    }
    pendingPresetDelete?.let { preset ->
        AlertDialog(
            onDismissRequest = { pendingPresetDelete = null },
            title = { Text("删除预设") },
            text = { Text("确定删除预设「${preset.name}」吗？当前卡片样式不会改变。".withUiMood(warning = true)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val currentSetting = latestSettings.displaySetting
                        val remaining = currentSetting.customDrawerAppearances.filterNot { it.id == preset.id }
                        val savedBefore = currentSetting.effectiveDrawerAppearance().normalized()
                        val nextSavedAppearance = if (savedBefore.presetId == preset.id) {
                            savedBefore.copy(presetId = DrawerAppearance.CUSTOM_PRESET_ID)
                        } else {
                            savedBefore
                        }
                        val nextDraft = if (latestAppearance.presetId == preset.id) {
                            latestAppearance.copy(presetId = DrawerAppearance.CUSTOM_PRESET_ID)
                        } else {
                            latestAppearance
                        }
                        appearance = nextDraft
                        val nextDisplay = currentSetting.copy(
                            customDrawerAppearances = remaining,
                            drawerAppearance = nextSavedAppearance,
                        )
                        vm.updateSettings(latestSettings.copy(displaySetting = nextDisplay))
                        pendingPresetDelete = null
                        toaster.showMood("已删除预设「${preset.name}」", type = ToastType.Success)
                    }
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingPresetDelete = null }) { Text("取消") }
            },
        )
    }

    nicknameEditState.EditStateContent { nickname, onUpdate ->
        AlertDialog(
            onDismissRequest = { nicknameEditState.dismiss() },
            title = { Text(stringResource(R.string.chat_page_edit_nickname)) },
            text = {
                OutlinedTextField(
                    value = nickname,
                    onValueChange = onUpdate,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.chat_page_nickname_placeholder)) },
                )
            },
            confirmButton = {
                TextButton(onClick = { nicknameEditState.confirm() }) {
                    Text(stringResource(R.string.chat_page_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { nicknameEditState.dismiss() }) {
                    Text(stringResource(R.string.chat_page_cancel))
                }
            },
        )
    }
}

@Composable
private fun DrawerSectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content()
        }
    }
}

@Composable
private fun DrawerPresetChip(
    preset: DrawerAppearancePreset,
    selected: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Surface(
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clickable(onClick = onSelect)
                    .padding(start = 12.dp, end = if (canDelete) 2.dp else 12.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Text(
                    preset.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (canDelete) {
                Box(
                    modifier = Modifier
                        .clickable(onClick = onDelete)
                        .padding(horizontal = 8.dp, vertical = 11.dp),
                ) {
                    Text("×", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun DrawerColorRow(
    label: String,
    color: Long?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (color == null) {
            Text("跟随主题", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                "#%06X".format(Locale.ROOT, color and 0xFFFFFF),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(color.toInt()))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), CircleShape),
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = HugeIcons.ArrowRight01,
            contentDescription = "选择$label",
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DrawerColorEditDialog(
    field: DrawerColorField,
    current: Long?,
    onDismiss: () -> Unit,
    onPick: (Long?) -> Unit,
) {
    var hex by remember(field, current) { mutableStateOf(current?.let(::formatHexColor).orEmpty()) }
    val parsed = remember(hex) { parseHexColor(hex) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(field.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DrawerSwatchColors.forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(color.toInt()))
                                .border(
                                    width = if (parsed == color) 2.dp else 1.dp,
                                    color = if (parsed == color) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    shape = CircleShape,
                                )
                                .clickable { hex = formatHexColor(color) },
                        )
                    }
                }
                OutlinedTextField(
                    value = hex,
                    onValueChange = { hex = it },
                    singleLine = true,
                    isError = hex.isNotBlank() && parsed == null,
                    label = { Text("HEX 颜色") },
                    placeholder = { Text("#RRGGBB 或 #AARRGGBB") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (parsed != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("预览", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(parsed.toInt())),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    parsed?.let(onPick)
                    onDismiss()
                },
                enabled = parsed != null,
            ) { Text("确定") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    onPick(null)
                    onDismiss()
                }) { Text("用默认") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

@Composable
private fun DrawerSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun formatHexColor(value: Long): String =
    String.format(Locale.ROOT, "#%08X", value and 0xFFFFFFFFL)

private fun parseHexColor(input: String): Long? {
    val raw = input.trim().removePrefix("#")
    if (raw.isEmpty() || raw.any { it !in "0123456789abcdefABCDEF" }) return null
    return when (raw.length) {
        6 -> (raw.toLongOrNull(16) ?: return null) or 0xFF000000L
        8 -> raw.toLongOrNull(16)
        else -> null
    }
}

private fun imageAspect(path: String): Float {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, options)
    return if (options.outWidth > 0 && options.outHeight > 0) {
        options.outWidth.toFloat() / options.outHeight
    } else {
        1f
    }
}
