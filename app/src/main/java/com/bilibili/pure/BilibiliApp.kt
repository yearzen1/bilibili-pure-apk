package com.bilibili.pure

import android.app.Application
import android.os.Build
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.bilibili.pure.data.api.BilibiliClient
import com.bilibili.pure.data.download.DownloadManager
import com.bilibili.pure.data.local.PendingReportManager
import com.bilibili.pure.domain.progress.ProgressSync
import com.bilibili.pure.data.local.SessionStore
import com.bilibili.pure.data.repository.PlaybackRepository
import com.bilibili.pure.data.repository.HistoryRepository
import com.bilibili.pure.data.local.AppSettings
import com.bilibili.pure.data.local.WifiMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID

class BilibiliApp : Application(), ImageLoaderFactory {

    val settings by lazy { AppSettings(this) }
    val wifi by lazy { WifiMonitor(this) }
    val network by lazy {
        val prefs = getSharedPreferences("bili_prefs", MODE_PRIVATE)
        val id = prefs.getString("buvid3", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("buvid3", it).apply()
        }
        BilibiliClient(id) { sessions.current }
    }
    val playback by lazy { PlaybackRepository(network.api, network.httpClient) }
    val downloads by lazy {
        DownloadManager(this, playback, network.httpClient) { settings.wifiOnlyDownload && !wifi.isConnected() }
    }
    val graph by lazy { AppGraph(this) }
    val sessions by lazy { SessionStore(getSharedPreferences("bili_prefs", MODE_PRIVATE)) }

    private val progress by lazy {
        val queue = PendingReportManager(getSharedPreferences("bili_prefs", MODE_PRIVATE))
        val repository = HistoryRepository(network.api)
        ProgressSync({ sessions.current }, queue::all, queue::add, queue::remove) { session, aid, cid, seconds ->
            repository.reportProgress(session, aid, cid, seconds).isSuccess
        }
    }

    // 退出播放页时仍需发送最后一次进度，生命周期归应用所有。
    fun reportProgress(aid: Long, cid: Long, seconds: Long) {
        appScope.launch(Dispatchers.Main.immediate) { progress.report(aid, cid, seconds) }
    }

    fun flushProgress() {
        appScope.launch(Dispatchers.Main.immediate) { progress.flush() }
    }

    override fun onCreate() {
        super.onCreate()
        network.activateBuvidIfNeeded(appScope)
        Log.d(TAG, "App started")
        wifi.start()
        appScope.launch {
            wifi.wifiLost.collect {
                if (settings.wifiOnlyDownload) downloads.pauseForWifi()
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache(
                MemoryCache.Builder(this)
                    .maxSizeBytes(16 * 1024 * 1024)
                    .build()
            )
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_cache"))
                    .maxSizeBytes(50 * 1024 * 1024)
                    .build()
            }
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .okHttpClient { network.httpClient }
            // 列表滚动时大量图片淡入会持续申请新帧、增加绘制开销，
            // 跨淡入默认关闭，需要动画的地方用 ImageRequest 单独开。
            .crossfade(false)
            .build()
    }

    companion object {
        const val TAG = "BiliPure"
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
