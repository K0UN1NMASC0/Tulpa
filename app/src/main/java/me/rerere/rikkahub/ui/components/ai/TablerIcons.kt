package me.rerere.rikkahub.ui.components.ai

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * 从 Tabler Icons（MIT，https://tabler.io/icons）内联的描边图标。
 *
 * 只挑用得到的几个，把 SVG path 直接写成 ImageVector，避免引入整套图标库。
 * 24×24 视口、2px 描边、圆头圆角；新增界面统一用这一风格。
 */
object TablerIcons {
    private fun build(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    /** 表情包（Tabler: cat） */
    val Cat: ImageVector = build(
        "tabler-cat",
        "M12 5c.67 0 1.35.09 2 .26 1.78-2 5.03-2.84 6.42-2.26 1.4.58-.42 7-.42 7 .57 1.07 1 2.24 1 3.44C21 17.9 16.97 21 12 21s-9-3-9-7.56c0-1.25.5-2.4 1-3.44 0 0-1.89-6.42-.5-7 1.39-.58 4.72.23 6.5 2.23A9.04 9.04 0 0 1 12 5Z",
        "M8 14v.5",
        "M16 14v.5",
        "M11.25 16.25h1.5L12 17l-.75-.75Z",
    )

    /** 模型切换（星芒） */
    val Sparkles: ImageVector = build(
        "tabler-sparkles",
        "M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .962 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.962 0z",
    )

    /** 搜索设置 + 思考深度（灯泡） */
    val Bulb: ImageVector = build(
        "tabler-bulb",
        "M15 14c.2-1 .7-1.7 1.5-2.5 1-.9 1.5-2.2 1.5-3.5A6 6 0 0 0 6 8c0 1 .2 2.2 1.5 3.5.7.7 1.3 1.5 1.5 2.5",
        "M9 18h6",
        "M10 22h4",
    )

    /** 线下见面（Tabler: moon-stars，路径取自素材 moon-stars.svg） */
    val MoonStars: ImageVector = build(
        "tabler-moon-stars",
        "M12 3c.132 0 .263 0 .393 0a7.5 7.5 0 0 0 7.92 12.446a9 9 0 1 1 -8.313 -12.454l0 .008",
        "M17 4a2 2 0 0 0 2 2a2 2 0 0 0 -2 2a2 2 0 0 0 -2 -2a2 2 0 0 0 2 -2",
        "M19 11h2m-1 -1v2",
    )

    /** 线下见面状态（Tabler: heart） */
    val Heart: ImageVector = build(
        "tabler-heart",
        "M19.5 12.572l-7.5 7.428l-7.5 -7.428a5 5 0 1 1 7.5 -6.566a5 5 0 1 1 7.5 6.572",
    )

    /** 下雪天气（Tabler: snowflake） */
    val Snowflake: ImageVector = build(
        "tabler-snowflake",
        "M10 4l2 1l2 -1",
        "M12 2v6.5l3 1.72",
        "M17.928 6.268l.134 2.232l1.866 1.232",
        "M20.66 7l-5.629 3.25l.01 3.458",
        "M19.928 14.268l-1.866 1.232l-.134 2.232",
        "M20.66 17l-5.629 -3.25l-2.99 1.738",
        "M14 20l-2 -1l-2 1",
        "M12 22v-6.5l-3 -1.72",
        "M6.072 17.732l-.134 -2.232l-1.866 -1.232",
        "M3.34 17l5.629 -3.25l-.01 -3.458",
        "M4.072 9.732l1.866 -1.232l.134 -2.232",
        "M3.34 7l5.629 3.25l2.99 -1.738",
    )

    /** 生理期记录（Tabler: calendar-heart） */
    val CalendarHeart: ImageVector = build(
        "tabler-calendar-heart",
        "M11.5 21h-5.5a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v4",
        "M16 3v4",
        "M8 3v4",
        "M4 11h16",
        "M18 22l3.35 -3.284a2.143 2.143 0 0 0 .005 -3.071a2.242 2.242 0 0 0 -3.129 -.006l-.224 .22l-.223 -.22a2.242 2.242 0 0 0 -3.128 -.006a2.143 2.143 0 0 0 -.006 3.071l3.355 3.296",
    )

    /** 修改记录（Tabler: pencil） */
    val Pencil: ImageVector = build(
        "tabler-pencil",
        "M4 20h4l10.5 -10.5a2.828 2.828 0 1 0 -4 -4l-10.5 10.5v4",
        "M13.5 6.5l4 4",
    )

    /** 删除记录（Tabler: trash） */
    val Trash: ImageVector = build(
        "tabler-trash",
        "M4 7l16 0",
        "M10 11l0 6",
        "M14 11l0 6",
        "M5 7l1 12a2 2 0 0 0 2 2h8a2 2 0 0 0 2 -2l1 -12",
        "M9 7v-3a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v3",
    )

    val ArrowLeft: ImageVector = build(
        "tabler-arrow-left",
        "M5 12l14 0",
        "M5 12l6 6",
        "M5 12l6 -6",
    )

    val Search: ImageVector = build(
        "tabler-search",
        "M3 10a7 7 0 1 0 14 0a7 7 0 1 0 -14 0",
        "M21 21l-6 -6",
    )

    val X: ImageVector = build(
        "tabler-x",
        "M18 6l-12 12",
        "M6 6l12 12",
    )

    /** 下拉菜单箭头（Tabler: chevron-down） */
    val ChevronDown: ImageVector = build(
        "tabler-chevron-down",
        "M6 9l6 6l6 -6",
    )

    /** 下雨天气（Tabler: umbrella） */
    val Umbrella: ImageVector = build(
        "tabler-umbrella",
        "M4 12a8 8 0 0 1 16 0z",
        "M12 12v6a2 2 0 0 0 4 0",
    )

    val Dots: ImageVector = build(
        "tabler-dots",
        "M4 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        "M18 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
    )

    val ArrowsUpDown: ImageVector = build(
        "tabler-arrows-up-down",
        "M7 3l0 18",
        "M10 6l-3 -3l-3 3",
        "M20 18l-3 3l-3 -3",
        "M17 21l0 -18",
    )

    val ArrowsShuffle: ImageVector = build(
        "tabler-arrows-shuffle",
        "M18 4l3 3l-3 3",
        "M18 20l3 -3l-3 -3",
        "M3 7h3a5 5 0 0 1 5 5a5 5 0 0 0 5 5h5",
        "M21 7h-5a4.978 4.978 0 0 0 -3 1m-4 8a4.984 4.984 0 0 1 -3 1h-3",
    )

    val ArrowUpRight: ImageVector = build(
        "tabler-arrow-up-right",
        "M17 7l-10 10",
        "M8 7l9 0l0 9",
    )

    val LayoutList: ImageVector = build(
        "tabler-layout-list",
        "M9 6l11 0",
        "M9 12l11 0",
        "M9 18l11 0",
        "M5 6l0 .01",
        "M5 12l0 .01",
        "M5 18l0 .01",
    )

    val LayoutGrid: ImageVector = build(
        "tabler-layout-grid",
        "M4 4m0 1a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
        "M14 4m0 1a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
        "M4 14m0 1a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
        "M14 14m0 1a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z",
    )
}
