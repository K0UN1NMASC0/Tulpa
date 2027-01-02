package me.rerere.rikkahub.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineModePromptsTest {
    @Test
    fun `ordinary online chat gets no runtime instruction`() {
        assertNull(OfflineModePrompts.forTurn(isOffline = false, hasUsedOffline = false))
    }

    @Test
    fun `offline turn gets immersive instruction`() {
        val instruction = OfflineModePrompts.forTurn(isOffline = true, hasUsedOffline = false)
        assertSame(OfflineModePrompts.OFFLINE, instruction)
        assertTrue(instruction!!.contains("线下"))
        assertTrue(instruction.contains("不受日常"))
    }

    @Test
    fun `turning offline ends long replies on the very next online turn`() {
        val instruction = OfflineModePrompts.forTurn(isOffline = true, hasUsedOffline = true)
        assertSame(OfflineModePrompts.OFFLINE, instruction)

        val backOnline = OfflineModePrompts.forTurn(isOffline = false, hasUsedOffline = true)
        assertSame(OfflineModePrompts.ONLINE_AFTER_OFFLINE, backOnline)
        assertTrue(backOnline!!.contains("立即收起"))
        assertTrue(backOnline.contains("300–600"))
        assertTrue(backOnline.contains("1200"))
    }

    @Test
    fun `weather defaults to snow and round trips both choices`() {
        assertEquals(OfflineWeather.Snow, OfflineWeather.fromRaw(null))
        assertEquals(OfflineWeather.Snow, OfflineWeather.fromRaw("snow"))
        assertEquals(OfflineWeather.Rain, OfflineWeather.fromRaw("rain"))
        assertEquals(OfflineWeather.Snow, OfflineWeather.fromRaw("unknown"))
    }
}
