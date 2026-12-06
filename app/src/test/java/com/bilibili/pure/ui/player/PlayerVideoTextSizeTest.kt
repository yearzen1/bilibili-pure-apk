package com.bilibili.pure.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerVideoTextSizeTest {

    @Test
    fun `subtitle scales with video content height`() {
        assertEquals(28.08f, PlayerVideoTextSize.subtitlePx(1080f), 0.01f)
    }

    @Test
    fun `danmaku base scales with video content height`() {
        assertEquals(25.92f, PlayerVideoTextSize.danmakuBasePx(1080f), 0.01f)
    }

    @Test
    fun `subtitle clamps for small and large players`() {
        assertEquals(24f, PlayerVideoTextSize.subtitlePx(720f), 0.01f)
        assertEquals(40f, PlayerVideoTextSize.subtitlePx(2160f), 0.01f)
    }

    @Test
    fun `danmaku base clamps for small and large players`() {
        assertEquals(20f, PlayerVideoTextSize.danmakuBasePx(720f), 0.01f)
        assertEquals(36f, PlayerVideoTextSize.danmakuBasePx(2160f), 0.01f)
    }

    @Test
    fun `sp conversion accounts for density and system font scale`() {
        assertEquals(16f, PlayerVideoTextSize.spForPx(28f, density = 1.75f, fontScale = 1.0f), 0.01f)
        assertEquals(
            8.85f,
            PlayerVideoTextSize.spForPx(28f, density = 2.75f, fontScale = 1.15f),
            0.01f
        )
    }
}
