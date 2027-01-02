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
    fun savedPresetRoundTripsBubbleStyles() {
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
    fun legacyBorderColorFallsBackForBothSidesButIndependentBordersRoundTrip() {
        val legacy = BubbleColorConfig(borderColor = 0xFFF4CFDB)
        assertEquals(0xFFF4CFDB, legacy.effectiveUserBorderColor)
        assertEquals(0xFFF4CFDB, legacy.effectiveAiBorderColor)

        val edited = legacy
            .withBorderColor(BubbleSide.USER, 0xFF123456)
            .withBorderColor(BubbleSide.AI, 0L)
        assertEquals(0xFF123456, edited.effectiveUserBorderColor)
        assertEquals(0L, edited.effectiveAiBorderColor)

        val restored = edited.toBubblePreset("custom_borders", "独立边框").toBubbleColorConfig()
        assertEquals(0xFF123456, restored.effectiveUserBorderColor)
        assertEquals(0L, restored.effectiveAiBorderColor)
    }

    @Test
    fun stickerStyleRoundTripsAndCanBeDifferentOnEachSide() {
        val userSticker = BubbleStickerConfig(
            imagePath = "/private/user.png",
            xFraction = 0.2f,
            yFraction = 0.3f,
            sizeScale = 1.6f,
        )
        val aiSticker = BubbleStickerConfig.HIDDEN
        val configured = BubbleColorConfig.DEFAULT
            .withSticker(BubbleSide.USER, userSticker)
            .withSticker(BubbleSide.AI, aiSticker)

        val restored = configured.toBubblePreset("custom_sticker", "自定义贴纸").toBubbleColorConfig()
        assertEquals(userSticker, restored.effectiveUserSticker)
        assertFalse(restored.effectiveAiSticker.enabled)
        assertEquals("/private/user.png", restored.effectiveUserSticker.imagePath)

        val encoded = JsonInstant.encodeToString(restored)
        assertEquals(restored, JsonInstant.decodeFromString<BubbleColorConfig>(encoded))
    }

    @Test
    fun materializingDefaultWingsSurvivesChangingPresetId() {
        val materialized = BubbleColorConfig.DEFAULT.materializedForEditing()
        val movedToCustom = materialized.copy(presetId = BubbleColorConfig.CUSTOM_PRESET_ID)
        assertTrue(movedToCustom.effectiveUserSticker.enabled)
        assertTrue(movedToCustom.effectiveAiSticker.enabled)
        assertTrue(movedToCustom.effectiveUserSticker.imagePath == null)
    }

    @Test
    fun stickerNormalizationClampsPositionAndScale() {
        val normalized = BubbleStickerConfig(
            xFraction = -3f,
            yFraction = 4f,
            sizeScale = 99f,
        ).normalized()
        assertEquals(BubbleStickerConfig.MIN_FRACTION, normalized.xFraction)
        assertEquals(BubbleStickerConfig.MAX_FRACTION, normalized.yFraction)
        assertEquals(BubbleStickerConfig.MAX_SCALE, normalized.sizeScale)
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
