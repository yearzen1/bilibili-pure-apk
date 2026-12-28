package com.bilibili.pure.data.download

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.bilibili.pure.BilibiliApp

internal fun downloadServiceLauncher(context: Context) = ForegroundServiceLauncher(
    start = {
        ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
    },
    onError = { e -> Log.e(BilibiliApp.TAG, "Failed to start download service", e) }
)

class DownloadService : Service() {

    private val manager by lazy { (application as BilibiliApp).downloads }
    private val stopWhenIdle: () -> Unit = {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onCreate() {
        super.onCreate()
        DownloadNotificationHelper.createChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = DownloadNotificationHelper.buildProgressNotification(
            context = this,
            title = "准备下载...",
            progress = 0,
            isIndeterminate = true
        )
        // startForegroundService() 后必须尽快 startForeground()，即使当前已无活跃下载。
        startForeground(DownloadNotificationHelper.NOTIFICATION_ID_PROGRESS, notification)
        manager.bindService(stopWhenIdle) { id, current, total, _ ->
            val downloads = manager.getDownloads()
            val downloading = downloads.find { it.id == id }
            if (downloading != null) {
                val progress = if (total > 0) (current * 100 / total).toInt() else 0
                val notification = DownloadNotificationHelper.buildProgressNotification(
                    context = this,
                    title = downloading.title,
                    progress = progress,
                    isIndeterminate = total <= 0
                )
                startForeground(DownloadNotificationHelper.NOTIFICATION_ID_PROGRESS, notification)
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        manager.unbindService(stopWhenIdle)
        super.onDestroy()
    }
}
