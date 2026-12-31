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
    /** 我的气泡边框色。null 表示沿用旧版的共用边框色 borderColor。 */
    val userBorderColor: Long? = null,
    /** TA 的气泡边框色。null 表示沿用旧版的共用边框色 borderColor。 */
    val aiBorderColor: Long? = null,
    /** 我的气泡贴纸。null 表示沿用旧版 Tulpa Pink 默认小翅膀。 */
    val userSticker: BubbleStickerConfig? = null,
    /** TA 的气泡贴纸。null 表示沿用旧版 Tulpa Pink 默认小翅膀。 */
    val aiSticker: BubbleStickerConfig? = null,
) {
    companion object {
        val DEFAULT = BubbleColorConfig()
        /** 当前配置是手动调整出来的（不属于任何已保存的预设）。 */
        const val CUSTOM_PRESET_ID = "custom"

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
                id = "mint_chocolate",
                name = "薄荷巧克力",
                userBubble = 0xFFD1F9F1,
                aiBubble = 0xFFE8FDFA,
                userText = 0xFF3B2425,
                aiText = 0xFF715D58,
                border = 0xFFB9E9DF,
                cornerRadius = 18,
            ),
            BubblePreset(
                id = "white_choco_strawberry",
                name = "白巧草莓乳",
                userBubble = 0xFFFAD8DF,
                aiBubble = 0xFFFFF3E8,
                userText = 0xFF8A4A5C,
                aiText = 0xFF6B4A45,
                border = 0xFFF29DB0,
                cornerRadius = 20,
            ),
            BubblePreset(
                id = "blue_curacao",
                name = "蓝柑冷泡茶",
                userBubble = 0xFFB7C7E1,
                aiBubble = 0xFFEEF4FF,
                userText = 0xFF2F3B52,
                aiText = 0xFF4A5A7A,
                border = 0xFF8696BC,
                cornerRadius = 16,
            ),
            BubblePreset(
                id = "strawberry_mousse",
                name = "草莓慕斯雪",
                userBubble = 0xFFFFCCE0,
                aiBubble = 0xFFFFF7F4,
                userText = 0xFF7E3D55,
                aiText = 0xFF7A5550,
                border = 0xFFFFC0D5,
                cornerRadius = 22,
            ),
            BubblePreset(
                id = "french_macaron",
                name = "法式马卡龙",
                userBubble = 0xFFFFAFC9,
                aiBubble = 0xFFF6D5FF,
                userText = 0xFF6E2E45,
                aiText = 0xFF4A3A6A,
                border = 0xFFFFFACB,
                cornerRadius = 18,
            ),
            BubblePreset(
                id = "vanilla_cream_cheese",
                name = "雪山香草酪",
                userBubble = 0xFFCBB4A7,
                aiBubble = 0xFFFEF6DF,
                userText = 0xFF3E2B2C,
                aiText = 0xFF5B3F41,
                border = 0xFFDCC9BD,
                cornerRadius = 14,
            ),
            BubblePreset(
                id = "creamy_strawberry_milk",
                name = "草莓厚牛乳",
                userBubble = 0xFFFFE0E6,
                aiBubble = 0xFFFFFCF4,
                userText = 0xFF7A4550,
                aiText = 0xFF6B4A48,
                border = 0xFFD3E8F4,
                cornerRadius = 20,
            ),
            BubblePreset(
                id = "mint_soda",
                name = "薄荷冰苏打",
                userBubble = 0xFFDFF6E3,
                aiBubble = 0xFFFFFEEE,
                userText = 0xFF3C5636,
                aiText = 0xFF5B4A3A,
                border = 0xFFCCE694,
                cornerRadius = 16,
            ),
            BubblePreset(
                id = "apple_apricot_tea",
                name = "苹果杏子茶",
                userBubble = 0xFFFBA9C0,
                aiBubble = 0xFFFFF2F4,
                userText = 0xFF5E2233,
                aiText = 0xFF6E3A42,
                border = 0xFFF0939C,
                cornerRadius = 18,
            ),
            BubblePreset(
                id = "peach_oolong",
                name = "蜜桃乌龙冻",
                userBubble = 0xFFF1B9DC,
                aiBubble = 0xFFFEF0F2,
                userText = 0xFF5E2A47,
                aiText = 0xFF6E4055,
                border = 0xFFF4B8D0,
                cornerRadius = 20,
            ),
        )

        fun fromPreset(preset: BubblePreset): BubbleColorConfig = preset.toBubbleColorConfig()
    }
}

@Serializable
data class BubblePreset(
    val id: String,
    val name: String,
    val userBubble: Long,
    val aiBubble: Long,
    val userText: Long,
    val aiText: Long,
    val border: Long,
    val cornerRadius: Int = 16,
    /** 新版独立边框色；旧预设 / 旧数据为 null 时回退 border。 */
    val userBorder: Long? = null,
    val aiBorder: Long? = null,
    val userSticker: BubbleStickerConfig? = null,
    val aiSticker: BubbleStickerConfig? = null,
)

enum class BubbleSide { USER, AI }

/**
 * 气泡外的小贴纸。
 *
 * xFraction / yFraction 是贴纸中心相对于气泡外框的位置：TA 的气泡以左上角为锚点，
 * 我的气泡以右上角为锚点（横向镜像）。数值按气泡宽高归一化，所以气泡内容变长时
 * 贴纸仍会跟着气泡走。sizeScale 以 28dp 为 1 倍。
 */
@Serializable
data class BubbleStickerConfig(
    val enabled: Boolean = true,
    /** 用户选择的本地图片路径（已复制到应用私有目录）；null 表示使用内置小翅膀。 */
    val imagePath: String? = null,
    val xFraction: Float = 0.04f,
    val yFraction: Float = 0f,
    val sizeScale: Float = 1f,
) {
    fun normalized(): BubbleStickerConfig = copy(
        xFraction = xFraction.coerceIn(MIN_FRACTION, MAX_FRACTION),
        yFraction = yFraction.coerceIn(MIN_FRACTION, MAX_FRACTION),
        sizeScale = sizeScale.coerceIn(MIN_SCALE, MAX_SCALE),
    )

    companion object {
        const val BASE_SIZE_DP = 28f
        const val MIN_SCALE = 0.4f
        const val MAX_SCALE = 2.5f
        const val MIN_FRACTION = 0f
        const val MAX_FRACTION = 1f
        val DEFAULT = BubbleStickerConfig()
        val HIDDEN = BubbleStickerConfig(enabled = false)
    }
}

fun BubblePreset.toBubbleColorConfig(): BubbleColorConfig = BubbleColorConfig(
    presetId = id,
    userBubbleColor = userBubble,
    aiBubbleColor = aiBubble,
    userTextColor = userText,
    aiTextColor = aiText,
    borderColor = border,
    cornerRadius = cornerRadius,
    enabled = true,
    userBorderColor = userBorder ?: border,
    aiBorderColor = aiBorder ?: border,
    userSticker = userSticker,
    aiSticker = aiSticker,
)

/** 把当前气泡配置存成可命名的预设（配色、圆角、独立边框与贴纸）。 */
fun BubbleColorConfig.toBubblePreset(id: String, name: String): BubblePreset = BubblePreset(
    id = id,
    name = name,
    userBubble = userBubbleColor,
    aiBubble = aiBubbleColor,
    userText = userTextColor,
    aiText = aiTextColor,
    border = borderColor,
    cornerRadius = cornerRadius,
    userBorder = effectiveUserBorderColor,
    aiBorder = effectiveAiBorderColor,
    userSticker = effectiveUserSticker,
    aiSticker = effectiveAiSticker,
)

private val BUBBLE_HEX_COLOR = Regex("^#?[0-9a-fA-F]{6}$")

/** 把 ARGB 色值显示为 #RRGGBB；气泡颜色编辑器不使用 alpha（透明度由显示设置单独控制）。 */
fun bubbleColorToHex(color: Long): String =
    "#" + (color.toInt() and 0xFFFFFF).toString(16).uppercase().padStart(6, '0')

/** 解析 6 位 RGB 色号，返回不透明的 ARGB Long；格式不对时返回 null。 */
fun parseBubbleColorHex(input: String): Long? {
    val value = input.trim()
    if (!BUBBLE_HEX_COLOR.matches(value)) return null
    val rgb = value.removePrefix("#").toLong(16)
    return 0xFF000000L or rgb
}

/** 兼容旧版：默认的 Tulpa Pink 预设带小翅膀。 */
val BubbleColorConfig.showBubbleWings: Boolean
    get() = enabled && presetId == "tulpa_pink"

/** 边框色优先用独立值；旧配置只设了 borderColor 时自动回退。 */
val BubbleColorConfig.effectiveUserBorderColor: Long
    get() = userBorderColor ?: borderColor

val BubbleColorConfig.effectiveAiBorderColor: Long
    get() = aiBorderColor ?: borderColor

fun BubbleColorConfig.borderColorFor(side: BubbleSide): Long =
    if (side == BubbleSide.USER) effectiveUserBorderColor else effectiveAiBorderColor

fun BubbleColorConfig.withBorderColor(side: BubbleSide, color: Long): BubbleColorConfig =
    if (side == BubbleSide.USER) copy(userBorderColor = color) else copy(aiBorderColor = color)

private fun BubbleColorConfig.legacySticker(): BubbleStickerConfig =
    if (presetId == "tulpa_pink") BubbleStickerConfig.DEFAULT else BubbleStickerConfig.HIDDEN

/** 兼容旧版只认 Tulpa Pink 的规则，同时允许任意新配置自带贴纸。 */
val BubbleColorConfig.effectiveUserSticker: BubbleStickerConfig
    get() = (userSticker ?: legacySticker()).normalized()

val BubbleColorConfig.effectiveAiSticker: BubbleStickerConfig
    get() = (aiSticker ?: legacySticker()).normalized()

fun BubbleColorConfig.stickerFor(side: BubbleSide): BubbleStickerConfig =
    if (side == BubbleSide.USER) effectiveUserSticker else effectiveAiSticker

fun BubbleColorConfig.withSticker(side: BubbleSide, sticker: BubbleStickerConfig): BubbleColorConfig =
    if (side == BubbleSide.USER) copy(userSticker = sticker.normalized()) else copy(aiSticker = sticker.normalized())

/**
 * 编辑任意一个字段前先固化旧配置的有效值，避免切到自定义预设时把另一边原本的
 * 小翅膀 / 共用边框意外丢掉。
 */
fun BubbleColorConfig.materializedForEditing(): BubbleColorConfig = copy(
    userBorderColor = effectiveUserBorderColor,
    aiBorderColor = effectiveAiBorderColor,
    userSticker = effectiveUserSticker,
    aiSticker = effectiveAiSticker,
)
