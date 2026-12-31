package me.rerere.rikkahub.data.model

import kotlinx.serialization.Serializable

/** 侧栏卡片上的一张自定义贴纸，坐标与尺寸均相对于卡片宽高，便于在不同屏幕尺寸复用。 */
@Serializable
data class DrawerSticker(
    val id: String = "",
    val imagePath: String = "",
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    /** 贴纸宽度 / 卡片宽度 */
    val sizeFraction: Float = 0.28f,
    /** 图片宽 / 高；用于根据宽度计算高度 */
    val aspectRatio: Float = 1f,
    /** 顺时针角度 */
    val rotation: Float = 0f,
) {
    fun normalized(): DrawerSticker = copy(
        xFraction = xFraction.coerceIn(0f, 1f),
        yFraction = yFraction.coerceIn(0f, 1f),
        sizeFraction = sizeFraction.coerceIn(MIN_SIZE_FRACTION, MAX_SIZE_FRACTION),
        aspectRatio = aspectRatio.coerceIn(0.2f, 5f),
        rotation = ((rotation % 360f) + 360f) % 360f,
    )

    companion object {
        const val MIN_SIZE_FRACTION = 0.05f
        const val MAX_SIZE_FRACTION = 0.8f
    }
}

/** 侧栏顶部资料卡的外观配置。颜色为 nullable 时沿用应用原先的奶白瓷盘配色。 */
@Serializable
data class DrawerAppearance(
    val backgroundImage: String = "",
    val backgroundColor: Long? = null,
    val textColor: Long? = null,
    val borderColor: Long? = null,
    /** 卧室（线下暗色）独立的一套配色；null 时使用内置的暗夜玫瑰色。 */
    val darkBackgroundColor: Long? = null,
    val darkTextColor: Long? = null,
    val darkBorderColor: Long? = null,
    val borderWidthDp: Float = 0f,
    val cornerRadiusDp: Float = 22f,
    val opacity: Float = 1f,
    /** 客厅（正常亮色）贴纸。 */
    val stickers: List<DrawerSticker> = emptyList(),
    /** 卧室（线下暗色）独立贴纸，坐标同样相对整张卡片。 */
    val darkStickers: List<DrawerSticker> = emptyList(),
    val presetId: String = DEFAULT_PRESET_ID,
) {
    fun normalized(): DrawerAppearance = copy(
        backgroundImage = backgroundImage.trim(),
        borderWidthDp = borderWidthDp.coerceIn(0f, 6f),
        cornerRadiusDp = cornerRadiusDp.coerceIn(0f, 36f),
        opacity = opacity.coerceIn(0.15f, 1f),
        stickers = normalizeStickers(stickers),
        darkStickers = normalizeStickers(darkStickers),
    )

    fun stickersFor(dark: Boolean): List<DrawerSticker> = if (dark) darkStickers else stickers

    fun withStickersFor(dark: Boolean, value: List<DrawerSticker>): DrawerAppearance =
        if (dark) copy(darkStickers = value) else copy(stickers = value)

    companion object {
        const val DEFAULT_PRESET_ID = "default"
        const val CUSTOM_PRESET_ID = "custom"
        const val MAX_STICKERS = 24
        val DEFAULT = DrawerAppearance()
        private fun normalizeStickers(stickers: List<DrawerSticker>): List<DrawerSticker> =
            stickers.asSequence()
                .filter { it.imagePath.isNotBlank() }
                .take(MAX_STICKERS)
                .map { it.normalized() }
                .toList()
    }
}

/** 用户保存的侧栏卡片外观预设。 */
@Serializable
data class DrawerAppearancePreset(
    val id: String,
    val name: String,
    val appearance: DrawerAppearance,
)
