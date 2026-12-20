package me.rerere.rikkahub.ui.components.message

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.R

/** Which top corner of the bubble the cloud wing hugs. */
enum class BubbleWingAnchor {
    Start,
    End,
}

/**
 * Geometry for the cloud-wing ornament that belongs to the default Tulpa Pink style.
 *
 * The wing is drawn outside the bubble's layout bounds: it must never move the text,
 * change the bubble's long-press hit rectangle, or get clipped by its Surface.
 */
internal object BubbleWingGeometry {
    const val PRESET_ID = "tulpa_pink"

    // 302 x 190 transparent-padded PNG exported from the reconstructed wing.
    const val WIDTH_DP = 28f
    const val HEIGHT_DP = WIDTH_DP * 190f / 302f
    const val OUTER_OVERHANG_DP = 11.3f
    const val TOP_OVERHANG_DP = 1.9f

    fun belongsToDefaultStyle(
        presetId: String,
        bubbleConfigEnabled: Boolean,
        showBubble: Boolean = true,
    ): Boolean = bubbleConfigEnabled && showBubble && presetId == PRESET_ID

    fun leftPx(
        bubbleWidthPx: Float,
        wingWidthPx: Float,
        outerOverhangPx: Float,
        anchor: BubbleWingAnchor,
    ): Float = when (anchor) {
        BubbleWingAnchor.Start -> -outerOverhangPx
        BubbleWingAnchor.End -> bubbleWidthPx + outerOverhangPx - wingWidthPx
    }

    fun topPx(topOverhangPx: Float): Float = -topOverhangPx
}

/**
 * Paints the local cloud-wing sprite after the bubble content, without adding a layout node.
 * AI bubbles use the left wing; user bubbles use the mirrored right wing.
 */
@Composable
internal fun Modifier.bubbleWing(
    anchor: BubbleWingAnchor,
    visible: Boolean,
): Modifier {
    if (!visible) return this
    val painter = painterResource(
        when (anchor) {
            BubbleWingAnchor.Start -> R.drawable.bubble_wing_left
            BubbleWingAnchor.End -> R.drawable.bubble_wing_right
        }
    )
    return drawWithContent {
        drawContent()
        val wingWidth = BubbleWingGeometry.WIDTH_DP.dp.toPx()
        val wingHeight = BubbleWingGeometry.HEIGHT_DP.dp.toPx()
        val left = BubbleWingGeometry.leftPx(
            bubbleWidthPx = size.width,
            wingWidthPx = wingWidth,
            outerOverhangPx = BubbleWingGeometry.OUTER_OVERHANG_DP.dp.toPx(),
            anchor = anchor,
        )
        val top = BubbleWingGeometry.topPx(BubbleWingGeometry.TOP_OVERHANG_DP.dp.toPx())
        translate(left = left, top = top) {
            with(painter) {
                draw(size = Size(wingWidth, wingHeight))
            }
        }
    }
}
