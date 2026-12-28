package com.bilibili.pure.domain.download

import com.bilibili.pure.domain.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DownloadActionsTest {
    private class Queue(
        val existing: DownloadInfo? = null,
        val enqueue: (List<BatchPageInfo>) -> DownloadStart = { error("unexpected") }
    ) : DownloadQueue {
        override fun getDownload(id: String): DownloadInfo? = existing?.takeIf { it.id == id }

        override fun startBatchDownload(
            bvid: String, videoTitle: String, cover: String, pages: List<BatchPageInfo>,
            quality: Int, qualityDesc: String
        ): DownloadStart = enqueue(pages)
    }

    @Test fun alreadyDownloadedVideoSkipsNetworkAndEnqueue() = runBlocking {
        val downloaded = DownloadInfo(
            "BV1_20", "BV1", 20, "title", "", 80, "1080P", "/legacy.mp4",
            status = DownloadInfo.STATUS_COMPLETED
        )
        val actions = DownloadActions(Queue(downloaded)) { _, _ -> error("unexpected") }
        assertTrue(actions.prepare(video).isFailure)
    }

    private val video = VideoInfo("BV1", 10, "title", "", "", VideoOwner(1, "", ""), VideoStat(), 20)
    private val quality = QualityOption(80, "1080P")

    @Test fun singleAndBatchUseSameQueueAndNeverReportFalseSuccess() {
        val actions = DownloadActions(Queue { pages ->
            assertEquals(10L, pages.single().aid)
            assertEquals(20L, pages.single().cid)
            DownloadStart.Skipped
        }) { _, _ -> error("unexpected") }
        assertTrue(actions.submit(video, quality, null).startsWith("未加入"))
        assertTrue(actions.submit(video, quality, listOf(VideoPage(20, 1, "", 3))).startsWith("未加入"))
    }

    @Test fun reportsForegroundServiceRestrictionsForSingleAndBatch() {
        val actions = DownloadActions(Queue { DownloadStart.ServiceUnavailable }) { _, _ -> error("unexpected") }
        assertTrue(actions.submit(video, quality, null).contains("下载服务"))
        assertTrue(actions.submit(video, quality, listOf(VideoPage(20, 1, "", 3))).contains("下载服务"))
    }

    @Test fun resolveFirstEpisodeAndDeduplicateOptions() = runBlocking {
        val actions = DownloadActions(Queue()) { _, cid ->
            assertEquals(21L, cid)
            Result.success(PlayUrlInfo(80, "mp4", 1000, listOf(80, 80), listOf("1080P", "other")))
        }
        val pages = listOf(VideoPage(21, 1, "", 3), VideoPage(22, 2, "", 4))
        assertEquals(listOf(quality), actions.prepare(video.copy(pages = pages)).getOrThrow())
    }
}
