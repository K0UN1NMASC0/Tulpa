package me.rerere.rikkahub.data.model

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable

/**
 * 气泡配色预设
 * 独立于主题系统，允许单独切换气泡颜色
 */
@Serializable
data class BubbleColorConfig(
    /** 预设ID，"custom"表示自定义 */
    val presetId: String = "tulpa_pink",
    /** 自定义时的用户气泡背景色 (ARGB hex) */
    val userBubbleColor: Long = 0xFFFCE5EB,
    /** 自定义时的AI气泡背景色 (ARGB hex) */
    val aiBubbleColor: Long = 0xFFFFFFFF,
    /** 自定义时的用户气泡文字色 (ARGB hex) */
    val userTextColor: Long = 0xFFA36779,
    /** 自定义时的AI气泡文字色 (ARGB hex) */
    val aiTextColor: Long = 0xFFA36779,
    /** 气泡边框色 (ARGB hex)，0表示无边框 */
    val borderColor: Long = 0xFFF4CFDB,
    /** 气泡圆角大小 (dp)，4=偏方形，16=默认圆角 */
    val cornerRadius: Int = 19,
    /** 是否启用自定义气泡（false则使用主题默认） */
    val enabled: Boolean = true,
) {
    companion object {
        val DEFAULT = BubbleColorConfig()

        /** 内置预设列表 */
        val PRESETS = listOf(
            BubblePreset(
                id = "tulpa_pink",
                name = "Tulpa Pink",
                userBubble = 0xFFFCE5EB,
                aiBubble = 0xFFFFFFFF,
                userText = 0xFFA36779,
                aiText = 0xFFA36779,
                border = 0xFFF4CFDB,
                cornerRadius = 19,
            ),
            BubblePreset(
                id = "tulpa_kounloka",
                name = "Koun × 洛卡",
                userBubble = 0xFFF2C7D1,
                aiBubble = 0xFFFFE7B4,
                userText = 0xFF996975,
                aiText = 0xFF362000,
                border = 0x00000000,
                cornerRadius = 6,
            ),
            BubblePreset(
                id = "dark_minimal",
                name = "Dark Minimal",
                userBubble = 0xFF2D2D2D,
                aiBubble = 0xFF1A1A1A,
                userText = 0xFFE0E0E0,
                aiText = 0xFFCCCCCC,
                border = 0x00000000,
            ),
            BubblePreset(
                id = "ocean_blue",
                name = "Ocean Blue",
                userBubble = 0xFFDCEEFB,
                aiBubble = 0xFFF5F9FC,
                userText = 0xFF2C5F7C,
                aiText = 0xFF1A3A4A,
                border = 0xFFB3D4E8,
            ),
            BubblePreset(
                id = "lavender",
                name = "Lavender",
                userBubble = 0xFFE8DEFF,
                aiBubble = 0xFFF8F5FF,
                userText = 0xFF5B4A8A,
                aiText = 0xFF2D2341,
                border = 0xFFD4C4F0,
            ),
            BubblePreset(
                id = "mint",
                name = "Mint",
                userBubble = 0xFFD4F5E9,
                aiBubble = 0xFFF2FDF8,
                userText = 0xFF2A6B52,
                aiText = 0xFF1A3D31,
                border = 0xFFB0E5D0,
            ),
            BubblePreset(
                id = "cream_pudding",
                name = "奶油布丁",
                userBubble = 0xFFFFF1DC,
                aiBubble = 0xFFFFFBF2,
                userText = 0xFF8A6B4A,
                aiText = 0xFF6B5236,
                border = 0xFFF0DFC4,
                cornerRadius = 20,
            ),
            BubblePreset(
                id = "morandi",
                name = "莫兰迪",
                userBubble = 0xFFE6E4DE,
                aiBubble = 0xFFF6F5F1,
                userText = 0xFF6E6A63,
                aiText = 0xFF59564F,
                border = 0xFFD8D5CE,
                cornerRadius = 12,
            ),
            BubblePreset(
                id = "night_sail",
                name = "夜航",
                userBubble = 0xFF1F2A44,
                aiBubble = 0xFF16202F,
                userText = 0xFFD8E2F5,
                aiText = 0xFFC3CFE6,
                border = 0xFF2C3A5A,
                cornerRadius = 14,
            ),
            BubblePreset(
                id = "paper",
                name = "纸感",
                userBubble = 0xFFF3EADA,
                aiBubble = 0xFFFDF9F0,
                userText = 0xFF7A6A52,
                aiText = 0xFF5C4F3C,
                border = 0xFFE4D8C4,
                cornerRadius = 4,
            ),
            BubblePreset(
                id = "berry",
                name = "莓果",
                userBubble = 0xFFF6DEE6,
                aiBubble = 0xFFFFF5F8,
                userText = 0xFF8E4A63,
                aiText = 0xFF6E3448,
                border = 0xFFEBC3D3,
                cornerRadius = 18,
            ),
            BubblePreset(
                id = "matcha",
                name = "抹茶",
                userBubble = 0xFFE4EFD9,
                aiBubble = 0xFFF7FBF1,
                userText = 0xFF4F6B3C,
                aiText = 0xFF3D5530,
                border = 0xFFD2E3C2,
                cornerRadius = 16,
            ),
        )

        fun fromPreset(preset: BubblePreset): BubbleColorConfig {
            return BubbleColorConfig(
                presetId = preset.id,
                userBubbleColor = preset.userBubble,
                aiBubbleColor = preset.aiBubble,
                userTextColor = preset.userText,
                aiTextColor = preset.aiText,
                borderColor = preset.border,
                cornerRadius = preset.cornerRadius,
                enabled = true,
            )
        }
    }
}

data class BubblePreset(
    val id: String,
    val name: String,
    val userBubble: Long,
    val aiBubble: Long,
    val userText: Long,
    val aiText: Long,
    val border: Long,
    val cornerRadius: Int = 16,
)
