package me.rerere.rikkahub.data.model

import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.utils.JsonInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun savedPresetRoundTripsBubbleStylesButNotWings() {
        val edited = BubbleColorConfig(
            presetId = BubbleColorConfig.CUSTOM_PRESET_ID,
            userBubbleColor = 0xFFFCE5EBL,
            aiBubbleColor = 0xFFFFF8F1L,
            userTextColor = 0xFF6E3A4EL,
            aiTextColor = 0xFF8C4C60L,
            borderColor = 0L,
            cornerRadius = 27,
            enabled = true,
        )

        val preset = edited.toBubblePreset("custom_test", "草莓牛奶")
        val restored = preset.toBubbleColorConfig()

        assertEquals("custom_test", restored.presetId)
        assertEquals(edited.userBubbleColor, restored.userBubbleColor)
        assertEquals(edited.aiBubbleColor, restored.aiBubbleColor)
        assertEquals(edited.userTextColor, restored.userTextColor)
        assertEquals(edited.aiTextColor, restored.aiTextColor)
        assertEquals(0L, restored.borderColor)
        assertEquals(27, restored.cornerRadius)
        assertTrue(restored.enabled)
        assertFalse(restored.showBubbleWings)
    }

    @Test
    fun hexCodecKeepsAnOpaqueRgbColor() {
        assertEquals("#FCE5EB", bubbleColorToHex(0xFFFCE5EBL))
        assertEquals("#000000", bubbleColorToHex(0xFF000000L))
        assertEquals(0xFF123ABCL, parseBubbleColorHex(" #123abc "))
        assertEquals(0xFF000000L, parseBubbleColorHex("#000000"))
        assertNull(parseBubbleColorHex("#FFF"))
        assertNull(parseBubbleColorHex("not-a-color"))
    }

    @Test
    fun customPresetSurvivesJsonAndOldDisplaySettingsStillLoad() {
        val preset = BubbleColorConfig.DEFAULT.toBubblePreset("custom_json", "自定义")
        val decoded = JsonInstant.decodeFromString<BubblePreset>(JsonInstant.encodeToString(preset))
        assertEquals(preset, decoded)

        val oldDisplaySetting = JsonInstant.decodeFromString<DisplaySetting>("{}")
        assertTrue(oldDisplaySetting.customBubblePresets.isEmpty())
    }
}
