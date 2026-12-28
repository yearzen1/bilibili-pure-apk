package com.bilibili.pure.data.download

import android.content.Context
import android.util.Log
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.domain.download.*
import com.bilibili.pure.domain.model.DownloadInfo
import com.bilibili.pure.domain.port.PlaybackPort
import java.io.File
import java.util.concurrent.CopyOnWriteArraySet
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DownloadManager(
    private val context: Context,
    private val repository: PlaybackPort,
    private val client: okhttp3.Call.Factory,
    private val shouldPauseForWifi: () -> Boolean
) : DownloadPort {
    private companion object {
        const val TAG = BilibiliApp.TAG
        const val MAX_CONCURRENT_DOWNLOADS = 3
    }

    private val store = downloadListStore(context)
    private val sidecars = DownloadSidecars(repository)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val activeJobs = mutableMapOf<String, Job>()
    private val resolving = mutableMapOf<String, DownloadInfo>()
    // 取消 Job 后阻塞中的 IO 仍可能未返回。新任务必须等旧文件流关闭。
    private val fileLocks = Array(64) { Mutex() }
    private fun fileLock(id: String) = fileLocks[id.hashCode() and fileLocks.lastIndex]
    private val directory = File(context.getExternalFilesDir(null), "downloads")

    init {
        store.recover(directory)
    }

    private val transferGate = DownloadTransferGate(MAX_CONCURRENT_DOWNLOADS)
    private val serviceLauncher = downloadServiceLauncher(context)

    private var onProgressChanged: ((String, Long, Long, Long) -> Unit)? = null
    private var onIdle: (() -> Unit)? = null
    private val observers = CopyOnWriteArraySet<() -> Unit>()

    private val queueCoordinator = DownloadQueueCoordinator(
        scope = scope,
        persistPending = ::enqueuePendingDownloads,
        resolveUrl = ::resolveDownloadUrl,
        startTransfer = ::startResolvedDownload,
        markFailed = ::markResolutionFailed
    )

    override fun observeChanges(listener: () -> Unit): () -> Unit {
        observers.add(listener)
        return { observers.remove(listener) }
    }

    private fun publishChanges() = observers.forEach { it() }

    override fun getDownloads(): List<DownloadInfo> = store.all()

    override fun getDownload(id: String): DownloadInfo? = store.all().find { it.id == id }

    private fun updateDownload(id: String, update: (DownloadInfo) -> DownloadInfo) {
        val updated = store.update(id, update) ?: return
        if (!updated.isActiveTask) notifyIfIdle()
        publishChanges()
    }

    @Synchronized
    internal fun bindService(
        idle: () -> Unit,
        progress: (String, Long, Long, Long) -> Unit
    ) {
        onIdle = idle
        onProgressChanged = progress
        notifyIfIdle()
    }

    @Synchronized
    internal fun unbindService(idle: () -> Unit) {
        // 正常停服后可能已接到下一次启动请求，迟到的 onDestroy 不能清除新的启动标记。
        if (onIdle !== idle) return
        onIdle = null
        onProgressChanged = null
        serviceLauncher.markStopped()
    }

    @Synchronized
    private fun notifyIfIdle() {
        if (store.all().any { it.isActiveTask }) return
        val stop = onIdle ?: return
        unbindService(stop)
        stop()
    }

    @Synchronized
    private fun enqueuePendingDownloads(requests: List<DownloadInfo>): List<DownloadInfo> {
        val queued = store.enqueuePending(requests)
        if (queued.isEmpty()) return emptyList()
        if (!serviceLauncher.ensureStarted()) {
            queued.forEach { info ->
                updateDownload(info.id) { it.paused(it.fileSize) }
            }
            return emptyList()
        }
        queued.forEach { resolving[it.id] = it }
        publishChanges()
        return queued
    }

    private fun buildDownloadInfo(
        bvid: String,
        cid: Long,
        title: String,
        cover: String,
        quality: Int,
        qualityDesc: String,
        page: Int = 1,
        part: String = "",
        aid: Long = 0,
        durationSec: Long = 0
    ): DownloadInfo {
        directory.mkdirs()
        val file = newVideoFile(directory)
        return DownloadInfo(
            id = "${bvid}_${cid}",
            bvid = bvid,
            cid = cid,
            title = title,
            cover = cover,
            quality = quality,
            qualityDesc = qualityDesc,
            filePath = file.absolutePath,
            fileSize = file.length(),
            totalSize = -1,
            status = DownloadInfo.STATUS_PENDING,
            createTime = System.currentTimeMillis(),
            page = page,
            part = part,
            aid = aid,
            durationSec = durationSec
        )
    }

    override fun startBatchDownload(
        bvid: String,
        videoTitle: String,
        cover: String,
        pages: List<BatchPageInfo>,
        quality: Int,
        qualityDesc: String
    ): Int {
        if (pages.isEmpty()) return 0
        val requests = pages.map { page ->
            buildDownloadInfo(
                bvid = bvid,
                cid = page.cid,
                title = videoTitle,
                cover = cover,
                quality = quality,
                qualityDesc = qualityDesc,
                page = page.page,
                part = page.part,
                aid = page.aid,
                durationSec = page.durationSec
            )
        }
        return queueCoordinator.enqueue(requests)
    }

    private suspend fun resolveDownloadUrl(download: DownloadInfo): String? =
        repository.getPlayUrl(download.bvid, download.cid, download.quality).getOrNull()

    @Synchronized
    private fun startResolvedDownload(info: DownloadInfo, url: String) {
        // 只接受本次入队对象的回调，防止暂停、删除再入队后旧地址覆盖新任务。
        if (resolving[info.id] !== info) return
        resolving.remove(info.id)
        val job = scope.launch(start = CoroutineStart.LAZY) {
            fileLock(info.id).withLock {
                transferGate.run { downloadFile(info, url) }
            }
        }
        activeJobs[info.id] = job
        job.invokeOnCompletion {
            synchronized(this) {
                if (activeJobs[info.id] === job) activeJobs.remove(info.id)
            }
        }
        job.start()
    }

    @Synchronized
    private fun markResolutionFailed(info: DownloadInfo) {
        if (resolving[info.id] !== info) return
        resolving.remove(info.id)
        updateDownload(info.id) { it.failed() }
        Log.w(TAG, "Download failed to resolve: ${info.id}")
    }

    private suspend fun downloadFile(info: DownloadInfo, url: String) {
        val file = File(info.filePath)
        val startBytes = file.length()
        val task = currentCoroutineContext()
        fun publish(transform: (DownloadInfo) -> DownloadInfo) = synchronized(this) {
            task.ensureActive()
            updateDownload(info.id, transform)
        }
        publish { it.copy(status = DownloadInfo.STATUS_DOWNLOADING, fileSize = startBytes) }

        try {
            transferVideo(client, info, url, file, startBytes,
                onPlan = { plan ->
                    publish { current -> current.copy(totalSize = plan.total, fileSize = plan.offset) }
                },
                onProgress = { size, total, speed ->
                    synchronized(this) {
                        publish { current -> current.copy(fileSize = size, speed = speed) }
                        onProgressChanged?.invoke(info.id, size, total, speed)
                    }
                }
            )
            publish { it.completed(file.length()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val blocked = shouldPauseForWifi()
            publish { if (blocked) it.paused(file.length()) else it.failed(file.length()) }
            Log.e(TAG, "Download failed: ${info.id}", e)
            return
        }

        try {
            DownloadNotificationHelper.showCompleted(context, info.title)
        } catch (e: SecurityException) {
            Log.w(TAG, "Download notification unavailable", e)
        }
        try {
            sidecars.download(info, file)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Sidecar download failed: ${info.id}", e)
        }
    }

    @Synchronized
    override fun pauseDownload(id: String) {
        val download = getDownload(id)?.takeIf { it.isActiveTask } ?: return
        resolving.remove(id)
        activeJobs[id]?.cancel()
        updateDownload(id) {
            it.paused(File(download.filePath).length())
        }
    }

    fun pauseForWifi() {
        val active = getDownloads().filter { it.isActiveTask }
        if (active.isEmpty()) return
        Log.d(TAG, "Pausing ${active.size} downloads for wifi loss")
        active.forEach { d ->
            pauseDownload(d.id)
        }
    }

    @Synchronized
    override fun resumeDownload(id: String) {
        val download = getDownload(id) ?: return
        if (!download.canResume) return
        queueCoordinator.enqueue(listOf(download))
    }

    @Synchronized
    override fun deleteDownload(id: String) {
        val removed = store.remove(id) ?: return
        purge(removed)
        notifyIfIdle()
        publishChanges()
    }

    @Synchronized
    override fun clearCompleted() {
        store.removeCompleted().forEach(::purge)
        publishChanges()
    }

    private fun purge(download: DownloadInfo) {
        resolving.remove(download.id)
        activeJobs[download.id]?.cancel()
        if (store.all().any { it.filePath.equals(download.filePath, ignoreCase = true) }) return
        scope.launch {
            fileLock(download.id).withLock {
                File(download.filePath).delete()
                sidecars.delete(download.filePath)
            }
        }
    }
}
