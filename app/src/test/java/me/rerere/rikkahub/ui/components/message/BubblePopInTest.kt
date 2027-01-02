package me.rerere.rikkahub.ui.components.message

import org.junit.Assert.assertEquals
import org.junit.Test

class BubblePopInTest {
    @Test
    fun `stopped animation is opaque even if progress never started`() {
        assertEquals(1f, bubblePopAlpha(animate = false, animatedProgress = 0f), 0f)
    }

    @Test
    fun `running animation stays within the visible alpha range`() {
        assertEquals(0f, bubblePopAlpha(animate = true, animatedProgress = -0.1f), 0f)
        assertEquals(0.4f, bubblePopAlpha(animate = true, animatedProgress = 0.4f), 0f)
        assertEquals(1f, bubblePopAlpha(animate = true, animatedProgress = 1.1f), 0f)
    }
}
