package com.bilibili.pure.data.download

import com.bilibili.pure.data.model.DownloadInfo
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
}
