package com.bilibili.pure.data.download

import com.bilibili.pure.domain.download.formatRemaining
import com.bilibili.pure.domain.model.DownloadInfo
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadTransferTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun ignoredRangeReplacesThePrefixInsteadOfAppending() = runBlocking {
        val file = folder.newFile().apply { writeText("AB") }
        val plan = TransferPlan.fromResponse(2, 200, null, 5, 5)
        plan.write(file, "ABCDE".byteInputStream()) { _, _ -> }
        assertEquals("ABCDE", file.readText())
    }

    @Test
    fun ignoredRangeWithoutLengthChecksKnownTotalAndKeepsExistingBytesOnFailure() {
        val file = folder.newFile().apply { writeText("AB") }
        val plan = TransferPlan.fromResponse(2, 200, null, -1, 5)
        assertEquals(5L, plan.total)
        assertThrows(IOException::class.java) {
            runBlocking { plan.write(file, "ABC".byteInputStream()) { _, _ -> } }
        }
        assertEquals("AB", file.readText())
        runBlocking { plan.write(file, "ABCDE".byteInputStream()) { _, _ -> } }
        assertEquals("ABCDE", file.readText())
    }

    @Test
    fun fullRetryAfter416AlsoChecksKnownLength() {
        assertEquals(5L, TransferPlan.fromResponse(0, 200, null, -1, 5).total)
        assertThrows(IOException::class.java) {
            TransferPlan.fromResponse(0, 200, null, 3, 5)
        }
        assertThrows(IOException::class.java) {
            TransferPlan.fromResponse(0, 206, "bytes 0-2/3", 3, 5)
        }
    }

    @Test
    fun validatedRangeAppendsAtTheRequestedOffset() = runBlocking {
        val file = folder.newFile().apply { writeText("AB") }
        val plan = TransferPlan.fromResponse(2, 206, "bytes 2-4/5", 3, 5)
        plan.write(file, "CDE".byteInputStream()) { _, _ -> }
        assertEquals("ABCDE", file.readText())
    }

    @Test
    fun rejectsInvalidOffsetLengthOrChangedTotalBeforeWriting() {
        for (range in listOf(null, "bytes 3-4/5", "bytes 2-3/5", "bytes 2-5/6", "bytes 2-4/*")) {
            assertThrows(IOException::class.java) {
                TransferPlan.fromResponse(2, 206, range, -1, 5)
            }
        }
        assertThrows(IOException::class.java) {
            TransferPlan.fromResponse(2, 206, "bytes 2-4/5", 2, 5)
        }
        assertThrows(IOException::class.java) {
            TransferPlan.fromResponse(2, 416, "bytes */2", 0, 5)
        }
    }

    @Test
    fun prematureEndNeverReportsCompletion() {
        val plan = TransferPlan.fromResponse(0, 200, null, 5, -1)
        assertThrows(IOException::class.java) {
            runBlocking { plan.write(folder.newFile(), "ABC".byteInputStream()) { _, _ -> } }
        }
    }

    private fun task(id: String, path: String, status: Int) = DownloadInfo(
        id = id, bvid = id, cid = 1, title = "同名视频", cover = "",
        quality = 80, qualityDesc = "1080P", filePath = path, status = status
    )

    @Test
    fun restartKeepsCompletedPathAndSeparatesSharedLegacyPartials() {
        val path = folder.newFile().apply { writeText("ABC") }.absolutePath
        val completed = task("A", path, DownloadInfo.STATUS_COMPLETED)
        val interrupted = task("B", path, DownloadInfo.STATUS_DOWNLOADING)
        val queued = task("C", path, DownloadInfo.STATUS_PENDING)
        val items = recoverDownloads(listOf(completed, interrupted, queued), folder.root)
        assertEquals(completed, items[0])
        assertEquals(3, items.map { it.filePath }.distinct().size)
        for (item in items.drop(1)) {
            assertEquals(DownloadInfo.STATUS_PAUSED, item.status)
            assertEquals(0L, item.fileSize)
        }
        assertEquals(items, recoverDownloads(items, folder.root))
    }

    @Test
    fun interruptedTransferKeepsActualBytesOnDisk() {
        val path = folder.newFile().apply { writeText("ABC") }.absolutePath
        val item = task("A", path, DownloadInfo.STATUS_DOWNLOADING)
        val restored = recoverDownloads(listOf(item), folder.root).single()
        assertEquals(path, restored.filePath)
        assertEquals(3L, restored.fileSize)
        assertEquals(DownloadInfo.STATUS_PAUSED, restored.status)
        assertNotEquals(newVideoFile(folder.root), newVideoFile(folder.root))
    }

    @Test
    fun legacyMetadataRoundTripsWithoutRenamingVideoOrChangingMissingDuration() {
        val original = """[{"id":"BV1_2","bvid":"BV1","cid":2,"title":"test","cover":"","quality":80,"qualityDesc":"1080P","filePath":"/legacy.mp4","status":2,"fileSize":42,"totalSize":42}]"""
        val codec = DownloadMetadataCodec()
        val item = codec.decode(original).single()
        assertEquals("/legacy.mp4", item.filePath)
        assertEquals(0L, item.durationSec)
        assertEquals("", item.part)
        assertEquals(1, item.page)
        assertEquals(DownloadInfo.STATUS_COMPLETED, item.status)
        assertEquals(item, codec.decode(codec.encode(listOf(item))).single())
    }

    @Test
    fun notificationsAndDownloadsUseTheSameTimeUnits() {
        for ((seconds, expected) in mapOf(
            0L to "剩余 1 秒以下", 59L to "剩余 59 秒", 60L to "剩余 1 分",
            61L to "剩余 1 分 1 秒", 3600L to "剩余 1 小时", 3661L to "剩余 1 小时 1 分"
        )) {
            assertEquals(expected, formatRemaining(seconds))
            assertEquals(expected, DownloadNotificationHelper.formatRemaining(seconds))
        }
    }

    @Test
    fun pendingPolicyRejectsQualityChangesAndDuplicateClaims() {
        var backing = listOf(task("A", "existing.mp4", DownloadInfo.STATUS_FAILED))
        val store = DownloadListStore({ backing }, { backing = it })
        val request = backing.single().copy(filePath = "new.mp4")
        assertEquals(0, store.enqueuePending(listOf(request.copy(quality = 32))).size)
        assertEquals(1, store.enqueuePending(listOf(request, request)).size)
        assertEquals("existing.mp4", backing.single().filePath)
    }

    @Test
    fun repeatedResumeHasExactlyOneOwner() = runBlocking {
        val item = task("A", "existing.mp4", DownloadInfo.STATUS_PAUSED)
        var backing = listOf(item)
        val store = DownloadListStore({ backing }, { backing = it })
        val requests = (1..20).map {
            async(Dispatchers.Default) { store.enqueuePending(listOf(item.copy(filePath = "new.mp4"))) }
        }
        val queued = requests.awaitAll().flatten().single()
        assertEquals("existing.mp4", queued.filePath)
        assertEquals(DownloadInfo.STATUS_PENDING, queued.status)
    }

    @Test
    fun repeatedProgressUsesOneSnapshotAndPersistsBeforePublishing() {
        var reads = 0
        var writes = 0
        var stored = listOf(task("A", "old.mp4", DownloadInfo.STATUS_DOWNLOADING))
        val store = DownloadListStore({ reads++; stored }, { writes++; stored = it })
        val initial = store.all()
        repeat(30) { index ->
            store.update("A") { it.copy(fileSize = index.toLong()) }
            assertEquals(stored, store.all())
        }
        assertEquals(1, reads)
        assertEquals(30, writes)
        assertNotEquals(initial, store.all())
        assertEquals(stored, DownloadListStore({ stored }, {}).all())
    }
}
