package com.bilibili.pure.domain.model

data class DownloadInfo(
    val id: String,
    val bvid: String,
    val cid: Long,
    val title: String,
    val cover: String,
    val quality: Int,
    val qualityDesc: String,
    val filePath: String,
    val fileSize: Long = 0,
    val totalSize: Long = -1,
    val status: Int = 0,
    val speed: Long = 0,
    val createTime: Long = System.currentTimeMillis(),
    val page: Int = 1,
    val part: String = "",
    val aid: Long = 0,
    /** 视频时长（秒），用于计算下载弹幕的分段数；旧记录为 0。 */
    val durationSec: Long = 0
) {
    companion object {
        const val STATUS_PENDING = 0
        const val STATUS_DOWNLOADING = 1
        const val STATUS_COMPLETED = 2
        const val STATUS_FAILED = 3
        const val STATUS_PAUSED = 4
    }
}
