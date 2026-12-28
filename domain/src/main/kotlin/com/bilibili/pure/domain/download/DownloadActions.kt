package com.bilibili.pure.domain.download

import com.bilibili.pure.domain.model.DownloadInfo
import com.bilibili.pure.domain.model.PlayUrlInfo
import com.bilibili.pure.domain.model.QualityOption
import com.bilibili.pure.domain.model.VideoInfo
import com.bilibili.pure.domain.model.VideoPage

/** 单 P 和批量任务共用持久化、地址解析和传输流程。 */
class DownloadActions(
    private val queue: DownloadQueue,
    private val resolve: suspend (String, Long) -> Result<PlayUrlInfo>
) {
    suspend fun prepare(video: VideoInfo): Result<List<QualityOption>> {
        val multiple = video.pages.orEmpty().size > 1
        val cid = if (multiple) video.pages.orEmpty().first().cid else video.cid
        if (!multiple) {
            queue.getDownload(video.bvid + "_" + cid)?.let {
                val reason = when (it.status) {
                    DownloadInfo.STATUS_COMPLETED -> "该视频已下载，可在“我的下载”中查看"
                    DownloadInfo.STATUS_PAUSED -> "下载已暂停，请到“我的下载”继续"
                    DownloadInfo.STATUS_FAILED -> "上次下载失败，请到“我的下载”重试"
                    else -> "正在下载中，请稍候"
                }
                return Result.failure(IllegalStateException(reason))
            }
        }
        return resolve(video.bvid, cid).mapCatching { info ->
            info.accept_quality.orEmpty().zip(info.accept_description.orEmpty()) { id, label ->
                QualityOption(id, label)
            }.distinctBy { it.quality }.also { check(it.isNotEmpty()) { "没有可用画质" } }
        }
    }

    fun submit(video: VideoInfo, quality: QualityOption, selected: List<VideoPage>?): String {
        val pages = selected?.map { BatchPageInfo(it.cid, it.page, it.part, video.aid, it.duration) }
            ?: listOf(BatchPageInfo(video.cid, 1, "", video.aid,
                video.pages?.find { it.cid == video.cid }?.duration ?: 0L))
        val result = queue.startBatchDownload(
            video.bvid, video.title, video.pic, pages, quality.quality, quality.description
        )
        val queued = when (result) {
            DownloadStart.ServiceUnavailable -> return DownloadStart.ServiceUnavailable.message
            DownloadStart.Skipped -> return "未加入下载队列，请查看“我的下载”"
            is DownloadStart.Queued -> result.count
        }
        return when {
            selected == null -> "已加入下载队列: " + video.title
            queued == pages.size -> "已加入下载队列: $queued 个分P"
            else -> "已加入 $queued 个分P，跳过 " + (pages.size - queued) + " 个"
        }
    }
}
