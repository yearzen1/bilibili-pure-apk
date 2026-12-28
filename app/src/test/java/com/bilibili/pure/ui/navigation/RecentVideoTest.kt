package com.bilibili.pure.ui.navigation

import com.bilibili.pure.domain.player.*
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentVideoTest {
    private val video = RecentVideo("BV1", "标题", "", "", 10, 100, 0)
    @Test fun skipVeryShortPlaysAndFinishedItems() {
        val recent = listOf(video)
        assertEquals(recent, recent.afterPlayback(video.copy(progress = 4)))
        assertEquals(emptyList<RecentVideo>(), recent.afterPlayback(video.copy(progress = 95)).continuing())
    }
    @Test fun newestFirstAndNoDuplicates() {
        val many = (1..40).fold(emptyList<RecentVideo>()) { acc, i -> acc.afterPlayback(video.copy(bvid = "BV$i")) }
        assertEquals(30, many.size)
        assertEquals(listOf("BV28", "BV40"), many.afterPlayback(video.copy(bvid = "BV28")).continuing().map { it.bvid })
    }
}
