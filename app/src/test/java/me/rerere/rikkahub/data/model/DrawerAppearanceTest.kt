package me.rerere.rikkahub.data.model

import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.data.datastore.effectiveDrawerAppearance
import me.rerere.rikkahub.utils.JsonInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerAppearanceTest {

    @Test
    fun legacyProfileImageIsUsedUntilTheNewAppearanceIsEdited() {
        val legacy = DisplaySetting(drawerProfileImage = "content://old/background.png")
        assertEquals("content://old/background.png", legacy.effectiveDrawerAppearance().backgroundImage)

        val edited = legacy.copy(
            drawerAppearance = DrawerAppearance(
                textColor = 0xFF6E3A4E,
                cornerRadiusDp = 28f,
            )
        )
        val effective = edited.effectiveDrawerAppearance()
        assertEquals("", effective.backgroundImage)
        assertEquals(0xFF6E3A4E, effective.textColor)

        val reset = legacy.copy(drawerAppearance = DrawerAppearance(presetId = DrawerAppearance.CUSTOM_PRESET_ID))
        assertEquals("", reset.effectiveDrawerAppearance().backgroundImage)
    }

    @Test
    fun normalizationClampsValuesAndCapsStickerCount() {
        val stickers = (0 until DrawerAppearance.MAX_STICKERS + 5).map { index ->
            DrawerSticker(
                id = "sticker_$index",
                imagePath = "sticker_$index.png",
                xFraction = 1.5f,
                yFraction = -0.5f,
                sizeFraction = 9f,
                aspectRatio = 0.01f,
                rotation = -450f,
            )
        }
        val normalized = DrawerAppearance(
            borderWidthDp = 99f,
            cornerRadiusDp = 99f,
            opacity = 0.01f,
            stickers = stickers,
        ).normalized()

        assertEquals(6f, normalized.borderWidthDp)
        assertEquals(36f, normalized.cornerRadiusDp)
        assertEquals(0.15f, normalized.opacity)
        assertEquals(DrawerAppearance.MAX_STICKERS, normalized.stickers.size)
        val sticker = normalized.stickers.first()
        assertEquals(1f, sticker.xFraction)
        assertEquals(0f, sticker.yFraction)
        assertEquals(DrawerSticker.MAX_SIZE_FRACTION, sticker.sizeFraction)
        assertEquals(0.2f, sticker.aspectRatio)
        assertEquals(270f, sticker.rotation)
    }

    @Test
    fun emptyStickerImagesAreDropped() {
        val normalized = DrawerAppearance(
            stickers = listOf(
                DrawerSticker(imagePath = ""),
                DrawerSticker(imagePath = "  "),
                DrawerSticker(id = "kept", imagePath = "/private/kept.png"),
            )
        ).normalized()
        assertEquals(listOf("kept"), normalized.stickers.map { it.id })
    }

    @Test
    fun drawerAppearanceAndPresetRoundTripThroughJson() {
        val appearance = DrawerAppearance(
            backgroundImage = "/private/bg.webp",
            backgroundColor = 0xFFF4D9E3,
            textColor = 0xFF3B2A31,
            borderColor = 0xFFFFD0DF,
            darkBackgroundColor = 0xFF241722,
            darkTextColor = 0xFFF7E6EE,
            darkBorderColor = 0x47F0B2C8,
            borderWidthDp = 2.5f,
            cornerRadiusDp = 30f,
            opacity = 0.82f,
            stickers = listOf(
                DrawerSticker(
                    id = "sticker_1",
                    imagePath = "/private/sticker.png",
                    xFraction = 0.12f,
                    yFraction = 0.34f,
                    sizeFraction = 0.26f,
                    aspectRatio = 1.25f,
                    rotation = 12f,
                )
            ),
            presetId = "custom",
        )
        val preset = DrawerAppearancePreset(id = "drawer_test", name = "测试", appearance = appearance)

        val restored = JsonInstant.decodeFromString<DrawerAppearancePreset>(JsonInstant.encodeToString(preset))
        assertEquals(preset, restored)
        assertEquals(0xFF241722, restored.appearance.darkBackgroundColor)
        assertEquals(0xFFF7E6EE, restored.appearance.darkTextColor)
        assertEquals(0x47F0B2C8L, restored.appearance.darkBorderColor)
        assertTrue(JsonInstant.encodeToString(appearance).contains("sticker_1"))
    }

    @Test
    fun legacyAppearanceJsonDefaultsToNoCustomBedroomColors() {
        val legacy = """{"backgroundImage":"","borderWidthDp":0.0,"cornerRadiusDp":22.0,"opacity":1.0,"presetId":"drawer_default"}"""
        val restored = JsonInstant.decodeFromString<DrawerAppearance>(legacy)
        assertEquals(null, restored.darkBackgroundColor)
        assertEquals(null, restored.darkTextColor)
        assertEquals(null, restored.darkBorderColor)
    }
}
