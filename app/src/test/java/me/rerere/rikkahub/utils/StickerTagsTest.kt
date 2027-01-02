package me.rerere.rikkahub.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerTagsTest {

    @Test
    fun `all historical formats normalize to canonical tag`() {
        assertEquals("前【表情包:偷看】后", StickerTags.normalize("前[[SEND_EMOJI: 偷看]]后"))
        assertEquals("前【表情包:偷看】后", StickerTags.normalize("前(表情包:偷看)后"))
        assertEquals("前【表情包:偷看】后", StickerTags.normalize("前（表情包:偷看）后"))
        assertEquals("前【表情包:偷看】后", StickerTags.normalize("前【表情包:偷看】后"))
    }

    @Test
    fun `normalize keeps custom url with title`() {
        assertEquals(
            "【表情包:猫猫|https://example.com/cat.png?a=1】",
            StickerTags.normalize("[[SEND_EMOJI: 猫猫|https://example.com/cat.png?a=1]]"),
        )
    }

    @Test
    fun `tokens preserve original order`() {
        val tokens = StickerTags.tokens("前【表情包:偷看】中[[SEND_EMOJI: 笑]]后")
        assertEquals(
            listOf(
                StickerTextToken.Text("前"),
                StickerTextToken.Sticker(StickerRef("偷看")),
                StickerTextToken.Text("中"),
                StickerTextToken.Sticker(StickerRef("笑")),
                StickerTextToken.Text("后"),
            ),
            tokens,
        )
    }

    @Test
    fun `blocks group consecutive stickers and keep order`() {
        val blocks = StickerTags.blocks("【表情包:a】【表情包:b】文字【表情包:c】")
        assertEquals(
            listOf(
                StickerContentBlock.Stickers(listOf(StickerRef("a"), StickerRef("b"))),
                StickerContentBlock.Text("文字"),
                StickerContentBlock.Stickers(listOf(StickerRef("c"))),
            ),
            blocks,
        )
    }

    @Test
    fun `parse custom url from tag`() {
        assertEquals(
            StickerRef(id = "猫猫", customUrl = "https://example.com/cat.png"),
            StickerTags.firstRef("【表情包:猫猫|https://example.com/cat.png】"),
        )
        assertEquals(
            StickerRef(id = "猫猫|not-a-url"),
            StickerTags.firstRef("【表情包:猫猫|not-a-url】"),
        )
    }

    @Test
    fun `strip incomplete tail during streaming`() {
        assertEquals("你好", StickerTags.stripIncompleteTail("你好 [[SEND_EMOJI: 偷"))
        assertEquals("你好", StickerTags.stripIncompleteTail("你好【表情包:偷"))
        assertEquals("你好【表情包:偷干】", StickerTags.stripIncompleteTail("你好【表情包:偷干】"))
    }

    @Test
    fun `pure sticker detection`() {
        assertTrue(StickerTags.isPureSticker("【表情包:a】\n[[SEND_EMOJI: b]]"))
        assertFalse(StickerTags.isPureSticker("你好【表情包:a】"))
        assertFalse(StickerTags.isPureSticker("普通文本"))
    }

    @Test
    fun `strip all removes every sticker token`() {
        assertEquals("前中后", StickerTags.stripAll("前【表情包:a】中(表情包:b)后"))
    }
}
