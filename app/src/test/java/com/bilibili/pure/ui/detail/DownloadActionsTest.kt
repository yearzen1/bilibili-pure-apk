package com.bilibili.pure.ui.detail

import com.bilibili.pure.data.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DownloadActionsTest {
    private val video = VideoInfo("BV1", 10, "title", "", "", VideoOwner(1, "", ""), VideoStat(), 20)
    private val quality = QualityOption(80, "1080P")

    @Test fun singleAndBatchUseSameQueueAndNeverReportFalseSuccess() {
        val actions = DownloadActions({ null }, { _, _ -> error("unexpected") }) { _, _, _, pages, _, _ ->
            assertEquals(10L, pages.single().aid)
            assertEquals(20L, pages.single().cid)
            0
        }
        assertTrue(actions.submit(video, quality, null).startsWith("未加入"))
        assertTrue(actions.submit(video, quality, listOf(VideoPage(20, 1, "", 3))).startsWith("未加入"))
    }

    @Test fun resolveFirstEpisodeAndDeduplicateOptions() = runBlocking {
        val actions = DownloadActions({ null }, { _, cid ->
            assertEquals(21L, cid)
            Result.success(PlayUrlInfo(80, "mp4", 1000, listOf(80, 80), listOf("1080P", "other")))
        }) { _, _, _, _, _, _ -> error("unexpected") }
        val pages = listOf(VideoPage(21, 1, "", 3), VideoPage(22, 2, "", 4))
        assertEquals(listOf(quality), actions.prepare(video.copy(pages = pages)).getOrThrow())
    }
}
