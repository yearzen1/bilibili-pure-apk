package com.bilibili.pure.domain.download

import com.bilibili.pure.domain.model.DownloadInfo

data class BatchPageInfo(
    val cid: Long,
    val page: Int,
    val part: String,
    val aid: Long,
    val durationSec: Long
)

sealed interface DownloadStart {
    data class Queued(val count: Int) : DownloadStart
    data object Skipped : DownloadStart
    data object ServiceUnavailable : DownloadStart {
        const val message = "系统未能启动下载服务，任务已暂停，请在应用前台重试"
    }
}

interface DownloadQueue {
    fun getDownload(id: String): DownloadInfo?
    fun startBatchDownload(
        bvid: String,
        videoTitle: String,
        cover: String,
        pages: List<BatchPageInfo>,
        quality: Int,
        qualityDesc: String
    ): DownloadStart
}

interface DownloadPort : DownloadQueue {
    fun getDownloads(): List<DownloadInfo>
    fun observeChanges(listener: () -> Unit): () -> Unit
    fun pauseDownload(id: String)
    fun resumeDownload(id: String): DownloadStart
    fun deleteDownload(id: String)
    fun clearCompleted()
}
