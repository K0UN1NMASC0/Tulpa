package me.rerere.rikkahub.ui.pages.setting

import me.rerere.rikkahub.ui.context.showMood

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dokar.sonner.ToastType
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.data.model.BubbleColorConfig
import me.rerere.rikkahub.data.model.BubblePreset
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ai.TablerIcons
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.Select
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel

@Composable
fun SettingPreferencesBeautifyPage(vm: SettingVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var displaySetting by remember(settings) { mutableStateOf(settings.displaySetting) }
    val navController = LocalNavController.current
    val toaster = LocalToaster.current
    var pendingCustomPresetDelete by remember { mutableStateOf<BubblePreset?>(null) }

    fun updateDisplaySetting(setting: DisplaySetting) {
        displaySetting = setting
        vm.updateSettings(settings.copy(displaySetting = setting))
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("美化") },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding + PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text("头像框") },
                ) {
                    item(
                        headlineContent = { Text("用户头像框") },
                        supportingContent = {
                            Text(
                                if (displaySetting.userAvatarFrame.enabled) "已启用 · 点击编辑"
                                else "未设置 · 点击编辑"
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = displaySetting.userAvatarFrame.enabled,
                                onCheckedChange = {
                                    updateDisplaySetting(
                                        displaySetting.copy(
                                            userAvatarFrame = displaySetting.userAvatarFrame.copy(enabled = it)
                                        )
                                    )
                                }
                            )
                        },
                        onClick = { navController.navigate(Screen.AvatarFrameEditor(target = "user")) },
                    )
                    item(
                        headlineContent = { Text("AI 头像框") },
                        supportingContent = {
                            Text(
                                if (displaySetting.assistantAvatarFrame.enabled) "已启用 · 点击编辑"
                                else "未设置 · 点击编辑"
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = displaySetting.assistantAvatarFrame.enabled,
                                onCheckedChange = {
                                    updateDisplaySetting(
                                        displaySetting.copy(
                                            assistantAvatarFrame = displaySetting.assistantAvatarFrame.copy(enabled = it)
                                        )
                                    )
                                }
                            )
                        },
                        onClick = { navController.navigate(Screen.AvatarFrameEditor(target = "assistant")) },
                    )
                }
            }

            item {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text("气泡配色") },
                ) {
                    item(
                        headlineContent = { Text("启用自定义气泡配色") },
                        supportingContent = { Text("关闭则使用主题默认颜色") },
                        trailingContent = {
                            Switch(
                                checked = displaySetting.bubbleColorConfig.enabled,
                                onCheckedChange = {
                                    updateDisplaySetting(
                                        displaySetting.copy(
                                            bubbleColorConfig = displaySetting.bubbleColorConfig.copy(enabled = it)
                                        )
                                    )
                                }
                            )
                        },
                    )
                    item(
                        headlineContent = { Text("配色预设") },
                        supportingContent = {
                            BubblePresetStrip(
                                presets = BubbleColorConfig.PRESETS + displaySetting.customBubblePresets,
                                selectedId = displaySetting.bubbleColorConfig.presetId,
                                customPresetIds = displaySetting.customBubblePresets.mapTo(mutableSetOf()) { it.id },
                                onDeleteCustomPreset = { preset -> pendingCustomPresetDelete = preset },
                                onSelect = { preset ->
                                    updateDisplaySetting(
                                        displaySetting.copy(
                                            bubbleColorConfig = BubbleColorConfig.fromPreset(preset)
                                        )
                                    )
                                },
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        },
                    )
                }
            }

            item {
                BubbleDesignerSection(
                    displaySetting = displaySetting,
                    settings = settings,
                    onDisplaySettingChange = ::updateDisplaySetting,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }

    pendingCustomPresetDelete?.let { preset ->
        CustomBubblePresetDeleteDialog(
            preset = preset,
            onDismiss = { pendingCustomPresetDelete = null },
            onConfirm = {
                val remaining = displaySetting.customBubblePresets.filterNot { it.id == preset.id }
                val nextConfig = if (displaySetting.bubbleColorConfig.presetId == preset.id) {
                    displaySetting.bubbleColorConfig.copy(presetId = BubbleColorConfig.CUSTOM_PRESET_ID)
                } else {
                    displaySetting.bubbleColorConfig
                }
                updateDisplaySetting(
                    displaySetting.copy(
                        customBubblePresets = remaining,
                        bubbleColorConfig = nextConfig,
                    )
                )
                pendingCustomPresetDelete = null
                toaster.showMood("已删除预设「${preset.name}」", type = ToastType.Success)
            },
        )
    }
}

@Composable
private fun BubblePresetStrip(
    presets: List<BubblePreset>,
    selectedId: String,
    customPresetIds: Set<String> = emptySet(),
    onDeleteCustomPreset: ((BubblePreset) -> Unit)? = null,
    onSelect: (BubblePreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        presets.forEach { preset ->
            val selected = preset.id == selectedId
            val isCustom = preset.id in customPresetIds
            Column(
                modifier = Modifier
                    .width(112.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(preset) }
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(14.dp),
                    )
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(18.dp)
                            .background(Color(preset.userBubble.toInt()), RoundedCornerShape(preset.cornerRadius.dp)),
                    )
                }
                Box(
                    modifier = Modifier
                        .width(68.dp)
                        .height(18.dp)
                        .background(Color(preset.aiBubble.toInt()), RoundedCornerShape(preset.cornerRadius.dp)),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isCustom && onDeleteCustomPreset != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { onDeleteCustomPreset(preset) }
                                .padding(2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = TablerIcons.X,
                                contentDescription = "删除自定义预设",
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
