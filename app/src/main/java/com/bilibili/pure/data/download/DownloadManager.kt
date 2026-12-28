package com.bilibili.pure.data.download

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.danmaku.DanmakuFileCodec
import com.bilibili.pure.data.model.DanmakuItem
import com.bilibili.pure.data.model.DownloadInfo
import com.bilibili.pure.data.repository.BilibiliRepository
import com.bilibili.pure.data.local.AppSettings
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Request
import java.io.File
import java.io.IOException

class DownloadManager(private val context: Context) {

    companion object {
        private const val TAG = BilibiliApp.TAG
        private const val PREFS_NAME = "bili_downloads"
        private const val KEY_DOWNLOADS = "downloads_list"
        private const val MAX_CONCURRENT_DOWNLOADS = 3
        /** 单视频最多下载 100 段（约 10 小时），避免异常时长导致请求失控。 */
        private const val MAX_DANMAKU_SEGMENTS = 100

        @Volatile
        private var instance: DownloadManager? = null

        fun getInstance(context: Context): DownloadManager {
            return instance ?: synchronized(this) {
                instance ?: DownloadManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val gson = Gson()
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val store = DownloadListStore(
        readAll = { readDownloads() },
        writeAll = { downloads ->
            prefs.edit().putString(KEY_DOWNLOADS, gson.toJson(downloads)).apply()
        }
    )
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
    private val serviceLauncher = ForegroundServiceLauncher(
        start = {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        },
        onError = { e -> Log.e(TAG, "Failed to start download service", e) }
    )

    private var onProgressChanged: ((String, Long, Long, Long) -> Unit)? = null
    private var onIdle: (() -> Unit)? = null
    @Volatile var onDownloadsChanged: (() -> Unit)? = null

    private val queueCoordinator = DownloadQueueCoordinator(
        scope = scope,
        persistPending = ::enqueuePendingDownloads,
        resolveUrl = ::resolveDownloadUrl,
        startTransfer = ::startResolvedDownload,
        markFailed = ::markResolutionFailed
    )

    private fun readDownloads(): List<DownloadInfo> {
        val json = prefs.getString(KEY_DOWNLOADS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<DownloadInfo>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "getDownloads parse error", e)
            emptyList()
        }
    }

    fun getDownloads(): List<DownloadInfo> = store.all()

    fun getDownload(id: String): DownloadInfo? = store.all().find { it.id == id }

    private fun updateDownload(id: String, update: (DownloadInfo) -> DownloadInfo) {
        val updated = store.update(id, update) ?: return
        if (!updated.isActiveTask) notifyIfIdle()
        onDownloadsChanged?.invoke()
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
        if (!startForegroundService()) {
            queued.forEach { info ->
                updateDownload(info.id) { it.copy(status = DownloadInfo.STATUS_PAUSED) }
            }
            return emptyList()
        }
        queued.forEach { resolving[it.id] = it }
        onDownloadsChanged?.invoke()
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

    data class BatchPageInfo(
        val cid: Long,
        val page: Int,
        val part: String,
        val aid: Long = 0,
        val durationSec: Long = 0
    )

    fun startBatchDownload(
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

    private suspend fun resolveDownloadUrl(download: DownloadInfo): String? {
        val api = BilibiliApi.create()
        val response = withContext(Dispatchers.IO) {
            api.getPlayUrl(bvid = download.bvid, cid = download.cid, qn = download.quality)
        }
        if (response.code != 0) {
            Log.w(TAG, "Batch download API error for P${download.page}: ${response.message}")
            return null
        }
        val url = response.data?.durl?.firstOrNull()?.url
        if (url.isNullOrEmpty()) {
            Log.w(TAG, "Batch download: no URL for P${download.page} ${download.part}")
        }
        return url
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
        updateDownload(info.id) { it.copy(status = DownloadInfo.STATUS_FAILED, speed = 0) }
        Log.w(TAG, "Download failed to resolve: ${info.id}")
    }

    /** @return true 表示服务已启动或已在运行；false 表示被系统限制、已记录日志。 */
    private fun startForegroundService(): Boolean = serviceLauncher.ensureStarted()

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
            val requestBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                .header("Referer", "https://www.bilibili.com/")
                .header("Cookie", buildString {
                    append("buvid3=${BilibiliApi.buvid3}")
                    if (BilibiliApi.loginCookies.isNotEmpty()) {
                        append("; ${BilibiliApi.loginCookies}")
                    }
                })

            if (startBytes > 0) {
                requestBuilder.header("Range", "bytes=$startBytes-")
            }

            val client = BilibiliApi.httpClient
            var response = client.newCall(requestBuilder.build()).execute()
            if (startBytes > 0 && response.code == 416) {
                response.close()
                task.ensureActive()
                response = client.newCall(requestBuilder.removeHeader("Range").build()).execute()
            }
            response.use {
                val body = it.body ?: throw IOException("Empty response body")
                val plan = TransferPlan.fromResponse(
                    if (it.request.header("Range") != null) startBytes else 0,
                    it.code, it.header("Content-Range"), body.contentLength(), info.totalSize
                )
                publish { current -> current.copy(totalSize = plan.total, fileSize = plan.offset) }
                plan.write(file, body.byteStream()) { size, speed ->
                    synchronized(this) {
                        publish { current -> current.copy(fileSize = size, speed = speed) }
                        onProgressChanged?.invoke(info.id, size, plan.total, speed)
                    }
                }
            }
            publish { it.copy(status = DownloadInfo.STATUS_COMPLETED, fileSize = file.length(), speed = 0) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val blocked = AppSettings.wifiOnlyDownload && !AppSettings.isWifiConnected(context)
            publish {
                it.copy(
                    status = if (blocked) DownloadInfo.STATUS_PAUSED else DownloadInfo.STATUS_FAILED,
                    fileSize = file.length(), speed = 0
                )
            }
            Log.e(TAG, "Download failed: ${info.id}", e)
            return
        }

        try {
            DownloadNotificationHelper.showCompleted(context, info.title)
        } catch (e: SecurityException) {
            Log.w(TAG, "Download notification unavailable", e)
        }
        try {
            downloadSubtitles(info, file)
            downloadDanmaku(info, file)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Sidecar download failed: ${info.id}", e)
        }
    }

    private suspend fun downloadSubtitles(info: DownloadInfo, videoFile: File) {
        if (info.aid == 0L) {
            Log.d(TAG, "Subtitle skip: aid=0 for ${info.id}")
            return
        }
        try {
            val repository = BilibiliRepository()
            val tracks = repository.getSubtitleTracks(info.aid, info.cid).getOrNull()
            if (tracks.isNullOrEmpty()) {
                Log.d(TAG, "Subtitle skip: no tracks for ${info.id}")
                return
            }
            val baseName = videoFile.nameWithoutExtension
            val dir = videoFile.parentFile ?: return
            for (track in tracks) {
                currentCoroutineContext().ensureActive()
                try {
                    val body = repository.getSubtitleContent(track.subtitleUrl).getOrNull() ?: continue
                    val subFile = File(dir, "${baseName}_${track.lan}.json")
                    withContext(Dispatchers.IO) {
                        subFile.writeText(Gson().toJson(body))
                    }
                    Log.d(TAG, "Subtitle saved: ${subFile.name} (${body.body.size} cues)")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Subtitle download failed for ${track.lan}: ${e.message}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Subtitle tracks fetch failed: ${e.message}")
        }
    }

    /**
     * 下载视频对应的完整弹幕并保存为 sidecar 文件。
     *
     * 弹幕属于附属内容：任何失败都只记日志，不改变视频下载状态。
     */
    private suspend fun downloadDanmaku(info: DownloadInfo, videoFile: File) {
        if (info.aid == 0L) {
            Log.d(TAG, "Danmaku skip: aid=0 for ${info.id}")
            return
        }
        val durationSec = if (info.durationSec > 0L) {
            info.durationSec
        } else {
            resolveDurationSec(info)
        }
        if (durationSec <= 0L) {
            Log.d(TAG, "Danmaku skip: duration unknown for ${info.id}")
            return
        }

        val repository = BilibiliRepository()
        val totalSegments = DanmakuFileCodec.segmentCount(durationSec)
            .coerceAtMost(MAX_DANMAKU_SEGMENTS)
        if (totalSegments <= 0) return

        val segments = LinkedHashMap<Int, List<DanmakuItem>>()
        var itemCount = 0
        for (index in 1..totalSegments) {
            currentCoroutineContext().ensureActive()
            val items = repository.getDanmakuSegment(info.aid, info.cid, index).getOrNull()
            if (items == null) {
                Log.w(TAG, "Danmaku segment failed: ${info.id} index=$index")
                continue
            }
            segments[index] = items
            itemCount += items.size
        }

        if (segments.isEmpty()) {
            Log.w(TAG, "Danmaku skip: no segments fetched for ${info.id}")
            return
        }

        currentCoroutineContext().ensureActive()
        try {
            DanmakuFileCodec.writeTo(videoFile, segments)
            Log.d(
                TAG,
                "Danmaku saved: ${DanmakuFileCodec.sidecarName(videoFile.name)} " +
                    "segments=${segments.size} items=$itemCount"
            )
        } catch (e: Exception) {
            Log.w(TAG, "Danmaku save failed: ${info.id}", e)
        }
    }

    /** 旧记录没有 durationSec 时，用视频信息接口兜底解析当前分 P 时长。 */
    private suspend fun resolveDurationSec(info: DownloadInfo): Long {
        return try {
            BilibiliRepository().getVideoInfo(info.bvid).getOrNull()
                ?.pages?.find { it.cid == info.cid }?.duration ?: 0L
        } catch (e: Exception) {
            Log.w(TAG, "Danmaku duration resolve failed: ${info.id}", e)
            0L
        }
    }

    @Synchronized
    fun pauseDownload(id: String) {
        val download = getDownload(id)?.takeIf { it.isActiveTask } ?: return
        resolving.remove(id)
        activeJobs[id]?.cancel()
        updateDownload(id) {
            it.copy(status = DownloadInfo.STATUS_PAUSED, fileSize = File(download.filePath).length(), speed = 0)
        }
    }

    fun pauseForWifi() {
        val active = getDownloads().filter {
            it.status == DownloadInfo.STATUS_PENDING || it.status == DownloadInfo.STATUS_DOWNLOADING
        }
        if (active.isEmpty()) return
        Log.d(TAG, "Pausing ${active.size} downloads for wifi loss")
        active.forEach { d ->
            pauseDownload(d.id)
        }
    }

    @Synchronized
    fun resumeDownload(id: String) {
        val download = getDownload(id) ?: return
        if (download.status != DownloadInfo.STATUS_PAUSED && download.status != DownloadInfo.STATUS_FAILED) return
        queueCoordinator.enqueue(listOf(download))
    }

    @Synchronized
    fun cancelDownload(id: String) {
        val removed = store.remove(id) ?: return
        purge(removed)
        notifyIfIdle()
        onDownloadsChanged?.invoke()
    }

    fun deleteDownload(id: String) {
        cancelDownload(id)
    }

    @Synchronized
    fun clearCompleted() {
        store.removeCompleted().forEach(::purge)
        onDownloadsChanged?.invoke()
    }

    private fun purge(download: DownloadInfo) {
        resolving.remove(download.id)
        activeJobs[download.id]?.cancel()
        if (store.all().any { it.filePath.equals(download.filePath, ignoreCase = true) }) return
        scope.launch {
            fileLock(download.id).withLock {
                File(download.filePath).delete()
                deleteSidecarFiles(download.filePath)
            }
        }
    }

    private fun deleteSidecarFiles(videoFilePath: String) {
        val file = File(videoFilePath)
        val dir = file.parentFile ?: return
        val baseName = file.nameWithoutExtension
        dir.listFiles()?.filter {
            it.name.startsWith("${baseName}_") && it.name.endsWith(".json")
        }?.forEach { it.delete() }
        DanmakuFileCodec.sidecarFile(file).delete()
    }
}
