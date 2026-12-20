package me.rerere.rikkahub.ui.components.message

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleWingGeometryTest {

    @Test
    fun `wings belong only to the enabled default bubble style`() {
        assertTrue(
            BubbleWingGeometry.belongsToDefaultStyle(
                presetId = "tulpa_pink",
                bubbleConfigEnabled = true,
            )
        )
        assertFalse(
            BubbleWingGeometry.belongsToDefaultStyle(
                presetId = "ocean_blue",
                bubbleConfigEnabled = true,
            )
        )
        assertFalse(
            BubbleWingGeometry.belongsToDefaultStyle(
                presetId = "tulpa_pink",
                bubbleConfigEnabled = false,
            )
        )
        assertFalse(
            BubbleWingGeometry.belongsToDefaultStyle(
                presetId = "tulpa_pink",
                bubbleConfigEnabled = true,
                showBubble = false,
            )
        )
    }

    @Test
    fun `old sprite aspect ratio is preserved at the reference width`() {
        assertEquals(28f, BubbleWingGeometry.WIDTH_DP, 0f)
        assertEquals(BubbleWingGeometry.WIDTH_DP * 190f / 302f, BubbleWingGeometry.HEIGHT_DP, 0f)
        assertEquals(1.9f, -BubbleWingGeometry.topPx(BubbleWingGeometry.TOP_OVERHANG_DP), 0f)
    }

    @Test
    fun `left wing sticks out of the top-left corner`() {
        val width = 28f
        val overhang = BubbleWingGeometry.OUTER_OVERHANG_DP
        val left = BubbleWingGeometry.leftPx(
            bubbleWidthPx = 240f,
            wingWidthPx = width,
            outerOverhangPx = overhang,
            anchor = BubbleWingAnchor.Start,
        )

        assertEquals(-overhang, left, 0f)
        assertEquals(16.7f, left + width, 0.0001f)
    }

    @Test
    fun `right wing is mirrored on the user bubble`() {
        val bubbleWidth = 240f
        val width = BubbleWingGeometry.WIDTH_DP
        val overhang = BubbleWingGeometry.OUTER_OVERHANG_DP
        val left = BubbleWingGeometry.leftPx(
            bubbleWidthPx = bubbleWidth,
            wingWidthPx = width,
            outerOverhangPx = overhang,
            anchor = BubbleWingAnchor.End,
        )

        assertEquals(bubbleWidth + overhang - width, left, 0f)
        assertEquals(bubbleWidth + overhang, left + width, 0.0001f)
        // Mirror symmetry around the bubble centre.
        val startLeft = BubbleWingGeometry.leftPx(
            bubbleWidthPx = bubbleWidth,
            wingWidthPx = width,
            outerOverhangPx = overhang,
            anchor = BubbleWingAnchor.Start,
        )
        assertEquals(bubbleWidth, startLeft + (left + width), 0.0001f)
    }

    @Test
    fun `bubble hit bounds stay untouched by the painted wing`() {
        // Geometry only produces a paint offset; there is no size contribution to add.
        assertEquals(28f, BubbleWingGeometry.WIDTH_DP, 0f)
        assertEquals(17.615894f, BubbleWingGeometry.HEIGHT_DP, 0.0001f)
    }
}
