package me.rerere.rikkahub.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BubblePresetTest {

    @Test
    fun wingsAreOnlyShownForTheDefaultTulpaPinkPreset() {
        assertTrue(BubbleColorConfig.DEFAULT.showBubbleWings)

        BubbleColorConfig.PRESETS
            .filterNot { it.id == "tulpa_pink" }
            .map { BubbleColorConfig.fromPreset(it) }
            .forEach { assertFalse(it.showBubbleWings) }
    }

    @Test
    fun disablingCustomBubblesAlsoHidesWings() {
        assertFalse(BubbleColorConfig(presetId = "tulpa_pink", enabled = false).showBubbleWings)
    }
}
