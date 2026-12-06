package com.bilibili.pure.ui.player.danmaku

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DanmakuLayoutTest {

    @Test
    fun `segment index is one based six minute windows`() {
        assertEquals(1, DanmakuLayout.segmentIndex(0L))
        assertEquals(1, DanmakuLayout.segmentIndex(359_999L))
        assertEquals(2, DanmakuLayout.segmentIndex(360_000L))
        assertEquals(2, DanmakuLayout.segmentIndex(719_999L))
        assertEquals(3, DanmakuLayout.segmentIndex(720_000L))
    }

    @Test
    fun `scroll lanes avoid overlap and drop when full`() {
        val lanes = DanmakuLayout.assignScrollLanes(
            timesMs = longArrayOf(0L, 0L, 0L),
            widthsPx = floatArrayOf(100f, 100f, 100f),
            laneCount = 2,
            screenWidthPx = 1000f,
            durationMs = 8000L,
            gapPx = 8f
        )

        assertArrayEquals(intArrayOf(0, 1, -1), lanes)
    }

    @Test
    fun `scroll lane is reused after previous item clears the right edge`() {
        val lanes = DanmakuLayout.assignScrollLanes(
            timesMs = longArrayOf(0L, 4000L),
            widthsPx = floatArrayOf(100f, 100f),
            laneCount = 1,
            screenWidthPx = 1000f,
            durationMs = 8000L,
            gapPx = 8f
        )

        assertArrayEquals(intArrayOf(0, 0), lanes)
    }

    @Test
    fun `scroll lane is reused after full duration`() {
        val lanes = DanmakuLayout.assignScrollLanes(
            timesMs = longArrayOf(0L, 8000L),
            widthsPx = floatArrayOf(100f, 100f),
            laneCount = 1,
            screenWidthPx = 1000f,
            durationMs = 8000L,
            gapPx = 8f
        )

        assertArrayEquals(intArrayOf(0, 0), lanes)
    }

    @Test
    fun `fixed lanes space items by display duration`() {
        val lanes = DanmakuLayout.assignFixedLanes(
            timesMs = longArrayOf(0L, 1000L, 4000L, 5000L),
            laneCount = 1,
            durationMs = 4000L,
            gapMs = 0L
        )

        assertArrayEquals(intArrayOf(0, -1, 0, -1), lanes)
    }

    @Test
    fun `first visible index uses binary search`() {
        val times = longArrayOf(0L, 1000L, 2000L, 3000L)

        assertEquals(0, DanmakuLayout.firstVisibleIndex(times, positionMs = 500L, maxAgeMs = 2000L))
        assertEquals(1, DanmakuLayout.firstVisibleIndex(times, positionMs = 2500L, maxAgeMs = 2000L))
        assertEquals(4, DanmakuLayout.firstVisibleIndex(times, positionMs = 5000L, maxAgeMs = 2000L))
        assertEquals(0, DanmakuLayout.firstVisibleIndex(LongArray(0), positionMs = 500L, maxAgeMs = 2000L))
    }

    @Test
    fun `content box letterboxes a wider container`() {
        val box = DanmakuLayout.contentBox(
            containerWidthPx = 2400f,
            containerHeightPx = 1080f,
            videoAspectRatio = 4f / 3f
        )

        assertEquals(1440f, box.widthPx, 0.01f)
        assertEquals(1080f, box.heightPx, 0.01f)
    }

    @Test
    fun `content box pillarboxes a narrower container`() {
        val box = DanmakuLayout.contentBox(
            containerWidthPx = 390f,
            containerHeightPx = 219f,
            videoAspectRatio = 16f / 9f
        )

        assertEquals(389.33f, box.widthPx, 0.05f)
        assertEquals(219f, box.heightPx, 0.01f)
    }

    @Test
    fun `danmaku control is available for online stat or local segments`() {
        assertTrue(DanmakuLayout.hasDanmakuAvailable(true, 15L, 0))
        assertFalse(DanmakuLayout.hasDanmakuAvailable(true, 0L, 3))
        assertTrue(DanmakuLayout.hasDanmakuAvailable(false, 0L, 2))
        assertFalse(DanmakuLayout.hasDanmakuAvailable(false, 0L, 0))
    }

    @Test
    fun `danmaku overlay attaches when local playback has a media url`() {
        assertTrue(DanmakuLayout.hasPlayableMedia("file:///storage/video.mp4"))
        assertTrue(DanmakuLayout.hasPlayableMedia("https://cdn/video.m4s"))
        assertFalse(DanmakuLayout.hasPlayableMedia(null))
        assertFalse(DanmakuLayout.hasPlayableMedia(""))
    }

    @Test
    fun `content box falls back to sixteen by nine for unknown aspect`() {
        val box = DanmakuLayout.contentBox(
            containerWidthPx = 1920f,
            containerHeightPx = 1080f,
            videoAspectRatio = 0f
        )

        assertEquals(1920f, box.widthPx, 0.01f)
        assertEquals(1080f, box.heightPx, 0.01f)
    }
}
