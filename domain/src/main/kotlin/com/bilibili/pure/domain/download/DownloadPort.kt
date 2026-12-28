package com.bilibili.pure.domain.download

import com.bilibili.pure.domain.model.DownloadInfo

data class BatchPageInfo(
    val cid: Long,
    val page: Int,
    val part: String,
    val aid: Long,
    val durationSec: Long
)

interface DownloadQueue {
    fun getDownload(id: String): DownloadInfo?
    fun startBatchDownload(
        bvid: String,
        videoTitle: String,
        cover: String,
        pages: List<BatchPageInfo>,
        quality: Int,
        qualityDesc: String
    ): Int
}

interface DownloadPort : DownloadQueue {
    fun getDownloads(): List<DownloadInfo>
    fun observeChanges(listener: () -> Unit): () -> Unit
    fun pauseDownload(id: String)
    fun resumeDownload(id: String)
    fun deleteDownload(id: String)
    fun clearCompleted()
}
