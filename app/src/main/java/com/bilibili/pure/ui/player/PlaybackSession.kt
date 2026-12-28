package com.bilibili.pure.ui.player

import com.bilibili.pure.data.model.DashStream
import com.bilibili.pure.data.model.PlayUrlInfo
import com.bilibili.pure.data.model.QualityOption
import com.bilibili.pure.data.model.VideoPage

/** 主线程上分配请求代次；A → B → A 时第一次 A 的结果同样失效。 */
internal class PlaybackRequests {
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
internal data class BoundEpisode(val aid: Long, val cid: Long)

internal val PlayerUiState.episode: BoundEpisode?
    get() = currentPage?.let { BoundEpisode(videoInfo?.aid ?: localAid, it.cid) }

internal fun PlayerUiState.loadingEpisode(page: VideoPage) =
    PlayerUiState(
        videoInfo = videoInfo,
        pages = pages,
        currentPage = page,
        title = title,
        localFiles = localFiles,
        localAid = localAid
    )

internal fun needsPlaybackConfirmation(
    wifiOnly: Boolean,
    isLocal: Boolean,
    isWifi: Boolean,
    mobileApproved: Boolean
): Boolean = wifiOnly && !isLocal && !isWifi && !mobileApproved

/** 仅展示当前账号实际可播的轨道。保留服务端排序，同画质沿用低码率优先规则。 */
internal class VideoQualities(info: PlayUrlInfo) {
    private val streams = info.dash?.video.orEmpty()
        .filter { it.getUrl().isNotBlank() }
        .groupBy { it.id }
        .mapValues { (_, tracks) -> tracks.minBy { it.bandwidth } }

    val options: List<QualityOption> = run {
        val labels = info.accept_quality.orEmpty().zip(info.accept_description.orEmpty()).toMap()
        val ids = (info.accept_quality.orEmpty() + streams.keys).distinct()
        ids.filter { it in streams }.map { id ->
            val stream = streams.getValue(id)
            val label = labels[id] ?: if (stream.height > 0) "${stream.height}P" else "画质 $id"
            QualityOption(id, label)
        }
    }

    fun streamFor(quality: QualityOption): DashStream? = streams[quality.quality]
}
