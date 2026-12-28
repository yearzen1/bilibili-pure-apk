package com.bilibili.pure.domain.player

import com.bilibili.pure.domain.model.*

/** 主线程上分配请求代次；A → B → A 时第一次 A 的结果同样失效。 */
class PlaybackRequests {
    private var episode = 0L
    private var subtitle = 0L

    fun beginEpisode(): Long {
        subtitle++
        return ++episode
    }

    fun beginSubtitle(): Long = ++subtitle
    fun acceptsEpisode(request: Long): Boolean = request == episode
    fun acceptsSubtitle(request: Long): Boolean = request == subtitle
}

/** 与已经交给播放器的媒体绑定。切换中的目标分 P 不能接收旧媒体的位置。 */
data class BoundEpisode(val aid: Long, val cid: Long) {
    fun startPositionMs(previous: BoundEpisode?, position: Long, resume: Long): Long =
        (if (previous == this) position else resume).coerceAtLeast(0)
}

/** 显式指定的分 P 优先，随后才使用观看记录。在线资源变化时允许回退到首集。 */
data class PlaybackPlaylist(
    val pages: List<VideoPage>,
    val selected: VideoPage,
    val title: String,
    val aid: Long,
    val files: Map<Long, String> = emptyMap()
)

fun onlinePlaylist(info: VideoInfo, requestedCid: Long?, lastCid: Long?): PlaybackPlaylist {
    val pages = info.pages.orEmpty().ifEmpty { listOf(VideoPage(info.cid, 1, "", 0)) }
    val selected = pages.find { it.cid == requestedCid } ?: pages.find { it.cid == lastCid } ?: pages.first()
    return PlaybackPlaylist(pages, selected, info.title, info.aid)
}

/** 用户点选的下载若已删除，不自动播放另一集。 */
fun localPlaylist(records: List<DownloadInfo>, bvid: String, cid: Long?): PlaybackPlaylist? {
    val completed = records.filter { it.bvid == bvid && it.status == DownloadInfo.STATUS_COMPLETED }
        .sortedBy { it.page }
    val pages = completed.map { VideoPage(it.cid, it.page, it.part, it.durationSec) }
    val selected = pages.firstOrNull { cid == null || it.cid == cid } ?: return null
    return PlaybackPlaylist(
        pages, selected, completed.first { it.cid == selected.cid }.title,
        completed.firstOrNull { it.aid != 0L }?.aid ?: 0L,
        completed.associate { it.cid to it.filePath }
    )
}

data class PlaybackMedia(
    val url: String,
    val qualities: VideoQualities,
    val video: DashStream?,
    val audio: DashStream?
)

fun selectMedia(info: PlayUrlInfo): PlaybackMedia? {
    val qualities = VideoQualities(info)
    val video = qualities.options.firstOrNull()?.let(qualities::streamFor)
    val url = video?.getUrl() ?: info.durl?.firstOrNull { it.url.isNotBlank() }?.url ?: return null
    val audio = info.dash?.audio?.firstOrNull { it.getUrl().isNotBlank() }
        ?: info.dash?.flac?.audio?.takeIf { it.getUrl().isNotBlank() }
    return PlaybackMedia(url, qualities, video, audio.takeIf { video != null })
}

fun needsPlaybackConfirmation(
    wifiOnly: Boolean,
    isLocal: Boolean,
    isWifi: Boolean,
    mobileApproved: Boolean
): Boolean = wifiOnly && !isLocal && !isWifi && !mobileApproved

/** 仅展示当前账号实际可播的轨道。保留服务端排序，同画质沿用低码率优先规则。 */
class VideoQualities(info: PlayUrlInfo) {
    private val streams = info.dash?.video.orEmpty()
        .filter { it.getUrl().isNotBlank() }
        .groupBy { it.id }
        .mapValues { (_, tracks) -> tracks.minBy { it.bandwidth } }

    val options: List<QualityOption> = run {
        val labels = info.accept_quality.orEmpty().zip(info.accept_description.orEmpty()).toMap()
        val ids = (info.accept_quality.orEmpty() + streams.keys).distinct()
        ids.filter { it in streams }.map { id ->
            val stream = streams.getValue(id)
            val label = labels[id]?.takeIf { it.isNotBlank() }
                ?: if (stream.height > 0) "${stream.height}P" else "画质 $id"
            QualityOption(id, label)
        }
    }

    fun streamFor(quality: QualityOption): DashStream? = streams[quality.quality]
}
