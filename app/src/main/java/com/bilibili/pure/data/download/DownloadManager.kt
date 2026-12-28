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

class DownloadManager internal constructor(
    private val store: DownloadListStore,
    private val directory: File,
    private val serviceLauncher: ForegroundServiceLauncher,
    private val scope: CoroutineScope,
    private val client: okhttp3.Call.Factory,
    private val shouldPauseForWifi: () -> Boolean,
    resolveUrl: suspend (DownloadInfo) -> String?,
    private val onVideoReady: suspend (DownloadInfo, File) -> Unit,
    private val deleteSidecars: (String) -> Unit
) : DownloadPort {
    constructor(
        context: Context,
        repository: PlaybackPort,
        client: okhttp3.Call.Factory,
        shouldPauseForWifi: () -> Boolean
    ) : this(
        store = downloadListStore(context),
        directory = File(context.getExternalFilesDir(null), "downloads"),
        serviceLauncher = downloadServiceLauncher(context),
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        client = client,
        shouldPauseForWifi = shouldPauseForWifi,
        resolveUrl = { repository.getPlayUrl(it.bvid, it.cid, it.quality).getOrNull() },
        onVideoReady = { info, file ->
            try {
                DownloadNotificationHelper.showCompleted(context, info.title)
            } catch (e: SecurityException) {
                Log.w(TAG, "Download notification unavailable", e)
            }
            currentCoroutineContext().ensureActive()
            DownloadSidecars(repository).download(info, file)
        },
        deleteSidecars = DownloadSidecars(repository)::delete
    )

    private companion object {
        const val TAG = BilibiliApp.TAG
        const val MAX_CONCURRENT_DOWNLOADS = 3
    }

    private val activeJobs = mutableMapOf<String, Job>()
    private val resolving = mutableMapOf<String, DownloadInfo>()
    // 取消 Job 后阻塞中的 IO 仍可能未返回。新任务必须等旧文件流关闭。
    private val fileLocks = Array(64) { Mutex() }
    private fun fileLock(id: String) = fileLocks[id.hashCode() and fileLocks.lastIndex]

    init {
        store.recover(directory)
    }

    private val transferGate = DownloadTransferGate(MAX_CONCURRENT_DOWNLOADS)

    private var onProgressChanged: ((String, Long, Long, Long) -> Unit)? = null
    private var onIdle: (() -> Unit)? = null
    private val observers = CopyOnWriteArraySet<() -> Unit>()

    private val queueCoordinator = DownloadQueueCoordinator(
        scope = scope,
        persistPending = store::enqueuePending,
        startService = ::startService,
        claimResolution = ::claimResolution,
        resolveUrl = resolveUrl,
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
        // 视频写完即可播放，但字幕和弹幕仍使用同一任务，必须等它退出才能停服。
        if (activeJobs.isNotEmpty() || store.all().any { it.isActiveTask }) return
        val stop = onIdle ?: return
        unbindService(stop)
        stop()
    }

    private fun startService(queued: List<DownloadInfo>): Boolean {
        val started = try {
            serviceLauncher.ensureStarted()
        } catch (e: SecurityException) {
            Log.w(TAG, "Download service permission denied", e)
            false
        }
        if (!started) {
            queued.forEach { info -> updateDownload(info.id) { it.paused(it.fileSize) } }
            return false
        }
        queued.forEach { resolving[it.id] = it }
        publishChanges()
        return true
    }

    @Synchronized
    private fun claimResolution(info: DownloadInfo, job: Job): Boolean {
        if (resolving[info.id] !== info) return false
        trackJob(info.id, job)
        return true
    }

    private fun trackJob(id: String, job: Job) {
        activeJobs[id] = job
        job.invokeOnCompletion {
            synchronized(this) {
                if (activeJobs[id] === job) {
                    activeJobs.remove(id)
                    notifyIfIdle()
                }
            }
        }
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
    ): DownloadStart {
        if (pages.isEmpty()) return DownloadStart.Skipped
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
        return synchronized(this) { queueCoordinator.enqueue(requests) }
    }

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
        trackJob(info.id, job)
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
            task.ensureActive()
            onVideoReady(info, file)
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

    @Synchronized
    fun pauseForWifi() {
        // 只响应 Wi-Fi 丢失事件。已确认的移动网络下载不会因开始下一分 P 而暂停。
        getDownloads().forEach { record ->
            if (record.isActiveTask) pauseDownload(record.id)
            else if (record.status == DownloadInfo.STATUS_COMPLETED) activeJobs[record.id]?.cancel()
        }
    }

    @Synchronized
    override fun resumeDownload(id: String): DownloadStart {
        val download = getDownload(id)?.takeIf { it.canResume } ?: return DownloadStart.Skipped
        return queueCoordinator.enqueue(listOf(download))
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
                deleteSidecars(download.filePath)
            }
        }
    }
}
