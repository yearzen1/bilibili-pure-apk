package com.bilibili.pure.data.download

import com.bilibili.pure.domain.download.BatchPageInfo
import com.bilibili.pure.domain.download.DownloadStart
import com.bilibili.pure.domain.model.DownloadInfo
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadManagerTest {
    @get:Rule val folder = TemporaryFolder()

    private val mediaUrl = "https://media.example/video.mp4"
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
            .code(200).message("OK").body("VIDEO".toResponseBody(null)).build()
    }.build()

    private fun CoroutineScope.testManager(
        pages: Int = 1,
        initial: List<DownloadInfo>? = null,
        mobile: Boolean = false,
        startService: () -> Unit = {},
        resolve: suspend (DownloadInfo) -> String = { mediaUrl },
        sidecars: suspend (DownloadInfo, File) -> Unit = { _, _ -> }
    ): DownloadManager {
        var records = initial ?: (1..pages).map { page ->
            DownloadInfo(
                "BV_$page", "BV", page.toLong(), "title", "", 80, "1080P",
                File(folder.root, "$page.mp4").absolutePath,
                status = DownloadInfo.STATUS_PAUSED, page = page, aid = 1L
            )
        }
        return DownloadManager(
            store = DownloadListStore({ records }, { records = it }),
            directory = folder.root,
            serviceLauncher = ForegroundServiceLauncher(startService, {}),
            scope = this,
            client = client,
            shouldPauseForWifi = { mobile },
            resolveUrl = resolve,
            onVideoReady = sidecars
        )
    }

    @Test fun sameTitleDoesNotShareFilesAndLegacyReferencesAreCounted() = runBlocking {
        withTimeout(2_000) {
            val manager = testManager(pages = 0)
            val idle = CompletableDeferred<Unit>()
            for (cid in 1L..2L) {
                val page = BatchPageInfo(cid, 1, "", 1, 100)
                manager.startBatchDownload("BV$cid", "same title", "", listOf(page), 80, "1080P")
            }
            manager.bindService({ idle.complete(Unit) }) { _, _, _, _ -> }
            idle.await()
            val (first, second) = manager.getDownloads()
            assertNotEquals(first.filePath, second.filePath)
            fun subtitle(info: DownloadInfo) =
                folder.newFile(File(info.filePath).nameWithoutExtension + "_zh.json")
            val firstSub = subtitle(first)
            val secondSub = subtitle(second)
            manager.deleteDownload(first.id)
            coroutineContext.job.children.toList().joinAll()
            assertFalse(File(first.filePath).exists())
            assertEquals("VIDEO", File(second.filePath).readText())
            assertFalse(firstSub.exists())
            assertTrue(secondSub.isFile)

            val shared = testManager(initial = listOf(first.copy(filePath = second.filePath), second))
            shared.deleteDownload(first.id)
            coroutineContext.job.children.toList().joinAll()
            assertTrue(File(second.filePath).exists())
            assertTrue(secondSub.isFile)
            shared.deleteDownload(second.id)
            coroutineContext.job.children.toList().joinAll()
            assertFalse(File(second.filePath).exists())
            assertFalse(secondSub.exists())
        }
    }

    @Test fun serviceRestrictionPausesTaskAndAllowsRetry() = runBlocking {
        withTimeout(2_000) {
            var starts = 0
            var resolutions = 0
            val manager = testManager(startService = {
                if (++starts == 1) throw IllegalStateException("restricted")
            }, resolve = {
                resolutions++
                mediaUrl
            })
            assertEquals(DownloadStart.ServiceUnavailable, manager.resumeDownload("BV_1"))
            assertEquals(DownloadInfo.STATUS_PAUSED, manager.getDownloads().single().status)
            assertEquals(0, resolutions)
            assertEquals(DownloadStart.Queued(1), manager.resumeDownload("BV_1"))
            assertEquals(DownloadStart.Skipped, manager.resumeDownload("BV_1"))
            val idle = CompletableDeferred<Unit>()
            manager.bindService({ idle.complete(Unit) }) { _, _, _, _ -> }
            idle.await()
            assertEquals(2, starts)
            assertEquals(1, resolutions)
        }
    }

    @Test fun removingLegacyVideoKeepsOtherVideosWithLongerNamesAndTheirSidecars() = runBlocking {
        val records = listOf("a_720P", "a_720P_720P").mapIndexed { index, name ->
            val file = folder.newFile("$name.mp4")
            folder.newFile("${name}_zh_Hans.json").writeText("subtitle $index")
            folder.newFile("$name.danmaku.json").writeText("danmaku $index")
            DownloadInfo("BV_$index", "BV", index.toLong(), name, "", 64, "720P",
                file.absolutePath, status = DownloadInfo.STATUS_COMPLETED)
        }
        val missing = folder.root.resolve("a_720P_other.mp4")
        val otherSubtitle = folder.newFile("a_720P_other_en.json")
        val manager = testManager(initial = records + records.last().copy(id = "BV_2", filePath = missing.path))
        manager.deleteDownload(records.first().id)
        coroutineContext.job.children.toList().joinAll()
        assertFalse(folder.root.resolve("a_720P.mp4").exists())
        assertFalse(folder.root.resolve("a_720P_zh_Hans.json").exists())
        assertFalse(folder.root.resolve("a_720P.danmaku.json").exists())
        assertTrue(folder.root.resolve("a_720P_720P.mp4").isFile)
        assertTrue(otherSubtitle.isFile)
        assertEquals("subtitle 1", folder.root.resolve("a_720P_720P_zh_Hans.json").readText())
        assertEquals("danmaku 1", folder.root.resolve("a_720P_720P.danmaku.json").readText())
    }

    @Test fun pauseCancelsInFlightAndQueuedResolutionButOtherPagesContinue() = runBlocking {
        withTimeout(2_000) {
            val resolved = mutableListOf<Int>()
            val started = CompletableDeferred<Unit>()
            val idle = CompletableDeferred<Unit>()
            val manager = testManager(pages = 3, resolve = { page ->
                resolved.add(page.page)
                if (page.page == 1) {
                    started.complete(Unit)
                    awaitCancellation()
                }
                mediaUrl
            })
            val pages = (1..3).map { BatchPageInfo(it.toLong(), it, "part", 1, 100) }
            manager.startBatchDownload("BV", "title", "", pages, 80, "1080P")
            manager.bindService({ idle.complete(Unit) }) { _, _, _, _ -> }
            started.await()
            assertFalse(idle.isCompleted)
            manager.pauseDownload("BV_2")
            manager.pauseDownload("BV_1")
            idle.await()
            assertEquals(listOf(1, 3), resolved)
            assertEquals(listOf(DownloadInfo.STATUS_PAUSED, DownloadInfo.STATUS_PAUSED,
                DownloadInfo.STATUS_COMPLETED), manager.getDownloads().map { it.status })
        }
    }

    @Test fun wifiLossStopsSidecarsWithoutPausingTheCompletedVideo() = runBlocking {
        withTimeout(2_000) {
            val started = CompletableDeferred<Unit>()
            val stopped = CompletableDeferred<Unit>()
            val idle = CompletableDeferred<Unit>()
            val manager = testManager(sidecars = { _, _ ->
                started.complete(Unit)
                try {
                    awaitCancellation()
                } finally {
                    stopped.complete(Unit)
                }
            })
            manager.resumeDownload("BV_1")
            manager.bindService({ idle.complete(Unit) }) { _, _, _, _ -> }
            started.await()
            assertFalse(idle.isCompleted)
            manager.pauseForWifi()
            idle.await()
            assertTrue(stopped.isCompleted)
            assertEquals(DownloadInfo.STATUS_COMPLETED, manager.getDownloads().single().status)
            assertEquals("VIDEO", File(manager.getDownloads().single().filePath).readText())
        }
    }

    @Test fun confirmedMobileTransferKeepsServiceUntilSidecarsFinish() = runBlocking {
        withTimeout(2_000) {
            val started = CompletableDeferred<Unit>()
            val finish = CompletableDeferred<Unit>()
            val idle = CompletableDeferred<Unit>()
            val manager = testManager(mobile = true, sidecars = { _, _ ->
                started.complete(Unit)
                finish.await()
            })
            manager.resumeDownload("BV_1")
            manager.bindService({ idle.complete(Unit) }) { _, _, _, _ -> }
            started.await()
            assertEquals(DownloadInfo.STATUS_COMPLETED, manager.getDownloads().single().status)
            assertFalse(idle.isCompleted)
            finish.complete(Unit)
            idle.await()
        }
    }
}
