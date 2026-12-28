package com.bilibili.pure.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPanelConfigTest {
    @Test
    fun `nested panels return to settings but direct panels close`() {
        val root = PlayerPanelType.SETTINGS
        for (page in PlayerPanelType.values()) {
            assertEquals(null, PlayerPanelConfig.previousPanel(page, page))
            if (page != root) assertEquals(root, PlayerPanelConfig.previousPanel(root, page))
        }
    }

    @Test
    fun `quality label fits narrow chips and large fonts without enlarging short labels`() {
        assertEquals(0.8f, PlayerPanelConfig.qualityLabelScale(300, 60, 240, 94), 0.001f)
        assertEquals(0.5f, PlayerPanelConfig.qualityLabelScale(160, 100, 240, 50), 0.001f)
        assertEquals(1f, PlayerPanelConfig.qualityLabelScale(120, 48, 240, 94), 0.001f)
    }

    @Test
    fun `formats speed labels with one or two decimals`() {
        assertEquals("0.5x", PlayerPanelConfig.formatSpeed(0.5f))
        assertEquals("0.75x", PlayerPanelConfig.formatSpeed(0.75f))
        assertEquals("1.0x", PlayerPanelConfig.formatSpeed(1.0f))
        assertEquals("1.25x", PlayerPanelConfig.formatSpeed(1.25f))
        assertEquals("2.5x", PlayerPanelConfig.formatSpeed(2.5f))
        assertEquals("3.0x", PlayerPanelConfig.formatSpeed(3.0f))
    }

    @Test
    fun `speed options cover the designed range`() {
        assertEquals(
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f),
            PlayerPanelConfig.SPEEDS
        )
    }

    @Test
    fun `danmaku area options expose the four designed choices`() {
        assertEquals(listOf(0.25f, 0.5f, 0.75f, 1.0f), PlayerPanelConfig.DANMAKU_AREAS.map { it.first })
        assertTrue(PlayerPanelConfig.DANMAKU_AREAS.all { it.second.isNotBlank() })
    }

    @Test
    fun `clamps custom danmaku text scale`() {
        assertEquals(0.6f, PlayerPanelConfig.clampDanmakuTextScale(0.3f), 0.01f)
        assertEquals(2.4f, PlayerPanelConfig.clampDanmakuTextScale(2.4f), 0.01f)
        assertEquals(3f, PlayerPanelConfig.clampDanmakuTextScale(3.5f), 0.01f)
        assertEquals(1.25f, PlayerPanelConfig.clampDanmakuTextScale(1.25f), 0.01f)
    }

    @Test
    fun `formats danmaku text scale as percentage`() {
        assertEquals("100%", PlayerPanelConfig.formatDanmakuTextScale(1f))
        assertEquals("125%", PlayerPanelConfig.formatDanmakuTextScale(1.25f))
        assertEquals("180%", PlayerPanelConfig.formatDanmakuTextScale(1.8f))
    }
}
