package me.rerere.rikkahub.ui.components.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class InputPetLayoutTest {
    @Test
    fun `expanded pet feet rest on input top edge`() {
        val inputTop = 1800f
        val expandedHeight = 492f

        val groundY = petGroundY(inputTop, expandedHeight, topBound = 72f)

        assertEquals(inputTop, groundY + expandedHeight, 0.01f)
    }

    @Test
    fun `expanded pet stays below top inset when there is not enough room`() {
        val topBound = 72f

        val groundY = petGroundY(inputTop = 500f, expandedHeight = 492f, topBound = topBound)

        assertEquals(topBound, groundY, 0.01f)
    }
}
