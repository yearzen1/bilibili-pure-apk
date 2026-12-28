package com.bilibili.pure.ui.player

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.domain.model.*
import com.bilibili.pure.domain.player.*
import com.bilibili.pure.domain.port.PlaybackPort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class PlaybackSource { ONLINE, LOCAL }

@Immutable
data class PlayerUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val videoUrl: String? = null,
    val videoInfo: VideoInfo? = null,
    val currentPage: VideoPage? = null,
    val pages: List<VideoPage> = emptyList(),
    val title: String = "",
    val resumePositionMs: Long = 0L,
    val availableQualities: List<QualityOption> = emptyList(),
    val currentQuality: QualityOption? = null,
    val dashVideo: DashStream? = null,
    val dashAudio: DashStream? = null,
    val localFiles: Map<Long, String> = emptyMap(),
    val localAid: Long = 0L,
    val availableSubtitles: List<SubtitleTrack> = emptyList(),
    val currentSubtitle: SubtitleTrack? = null,
    val subtitleCues: List<SubtitleCue> = emptyList(),
    val subtitleEnabled: Boolean = false,
    val subtitleOffsetX: Float = 0f,
    val subtitleOffsetY: Float = 0f,
    val videoShot: VideoShot? = null
)

class PlayerViewModel(
    private val repository: PlaybackPort,
    private val local: LocalPlaybackPort,
    private val preferences: PlaybackPreferencesPort,
    private val recordRecent: (RecentVideo) -> Unit = {}
) : ViewModel() {

    private var localCues: Map<String, List<SubtitleCue>> = emptyMap()
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val requests = PlaybackRequests()
    private var qualities: VideoQualities? = null

    /** 进度条缩略图按 cid 缓存，切换画质不重复请求。 */
    private val videoShotCache = mutableMapOf<Long, VideoShot>()

    private val _danmakuSegments = MutableStateFlow<Map<Int, List<DanmakuItem>>>(emptyMap())
    val danmakuSegments: StateFlow<Map<Int, List<DanmakuItem>>> = _danmakuSegments.asStateFlow()

    private val danmakuCache = mutableMapOf<Long, MutableMap<Int, List<DanmakuItem>>>()
    private val danmakuLoading = mutableSetOf<Pair<Long, Int>>()

    init {
        preferences.flush()
    }

    fun load(
        bvid: String,
        cid: Long? = null,
        source: PlaybackSource = PlaybackSource.ONLINE,
        detail: VideoInfo? = null
    ) {
        val request = requests.beginEpisode()
        qualities = null
        localCues = emptyMap()
        _uiState.value = PlayerUiState()
        _danmakuSegments.value = emptyMap()
        viewModelScope.launch {
            if (source == PlaybackSource.LOCAL) {
                val list = local.playlist(bvid, cid)
                if (!requests.acceptsEpisode(request)) return@launch
                if (list == null) {
                    _uiState.value = PlayerUiState(isLoading = false, error = "未找到本地下载")
                    return@launch
                }
                _uiState.value = PlayerUiState(
                    pages = list.pages, title = list.title, localFiles = list.files, localAid = list.aid
                )
                selectPage(list.selected)
                return@launch
            }

            // 详情内嵌首播复用当前分集列表。独立路由及手动重试仍刷新详情。
            val result = if (detail != null && detail.bvid == bvid) Result.success(detail)
                         else repository.getVideoInfo(bvid)
            if (!requests.acceptsEpisode(request)) return@launch
            val info = result.getOrElse { e ->
                _uiState.value = PlayerUiState(isLoading = false, error = e.message?.takeIf { it.isNotBlank() } ?: "加载失败")
                return@launch
            }
            val list = onlinePlaylist(info, cid, preferences.lastCid(info.aid))
            _uiState.value = PlayerUiState(videoInfo = info, pages = list.pages, title = list.title)
            selectPage(list.selected)
        }
    }

    fun selectPage(page: VideoPage) {
        val state = _uiState.value
        if (page !in state.pages) return
        val request = requests.beginEpisode()
        qualities = null
        localCues = emptyMap()
        val aid = state.videoInfo?.aid ?: state.localAid
        val loading = state.loadingEpisode(page).copy(resumePositionMs = preferences.resumeMs(aid, page.cid))
        _uiState.value = loading
        val localPath = state.localFiles[page.cid]
        if (localPath != null) {
            _danmakuSegments.value = emptyMap()
            viewModelScope.launch {
                val episode = local.open(localPath)
                if (!requests.acceptsEpisode(request)) return@launch
                if (episode == null) {
                    _uiState.value = loading.copy(isLoading = false, error = "本地视频文件不存在")
                    return@launch
                }
                localCues = episode.cues
                _danmakuSegments.value = episode.danmaku
                _uiState.value = loading.copy(videoUrl = episode.url, isLoading = false)
                restoreSubtitles(episode.tracks)
            }
            return
        }

        val info = state.videoInfo ?: return
        restoreDanmakuSegments(page.cid)
        loadPlayUrlDash(info.bvid, page.cid, request)
        loadSubtitles(info.aid, page.cid, request)
        loadVideoShot(info.aid, page.cid, request)
    }

    fun playbackFailed() {
        if (_uiState.value.videoUrl != null) failEpisode("播放失败，请检查网络或本地文件后重试")
    }

    private fun failEpisode(message: String) {
        val state = _uiState.value
        val page = state.currentPage ?: return
        // 保留分 P 列表和重试目标，失效的音轨、字幕与异步请求不能覆盖错误页。
        requests.beginEpisode()
        localCues = emptyMap()
        qualities = null
        _uiState.value = state.loadingEpisode(page).copy(isLoading = false, error = message)
    }

    fun selectQuality(quality: QualityOption) {
        val state = _uiState.value
        if (state.videoUrl == null || quality == state.currentQuality || quality !in state.availableQualities) return
        val stream = qualities?.streamFor(quality) ?: return
        _uiState.value = state.copy(
            currentQuality = quality,
            videoUrl = stream.getUrl(),
            dashVideo = stream
        )
    }

    /**
     * 请求某一段弹幕。仅在线播放可用；本地下载播放从 sidecar 读取，不发起网络请求。
     * 同一 cid + 分段的重复请求会被去重。
     */
    fun requestDanmakuSegment(segmentIndex: Int) {
        if (segmentIndex <= 0) return
        val state = _uiState.value
        val info = state.videoInfo ?: return
        val cid = state.currentPage?.cid ?: return
        val aid = info.aid
        if (aid == 0L) return

        val cached = danmakuCache[cid]?.get(segmentIndex)
        if (cached != null) {
            val keep = setOf(segmentIndex, segmentIndex - 1)
            _danmakuSegments.value = _danmakuSegments.value
                .filterKeys { it in keep } + (segmentIndex to cached)
            return
        }

        val key = cid to segmentIndex
        if (!danmakuLoading.add(key)) return
        viewModelScope.launch {
            repository.getDanmakuSegment(aid, cid, segmentIndex)
                .onSuccess { items ->
                    val cache = danmakuCache.getOrPut(cid) { mutableMapOf() }
                    cache[segmentIndex] = items
                    trimDanmakuCache(cid, cache)
                    if (_uiState.value.currentPage?.cid == cid) {
                        val keep = setOf(segmentIndex, segmentIndex - 1)
                        _danmakuSegments.value = _danmakuSegments.value
                            .filterKeys { it in keep } + (segmentIndex to items)
                    }
                }
            danmakuLoading.remove(key)
        }
    }

    private fun restoreDanmakuSegments(cid: Long) {
        _danmakuSegments.value = danmakuCache[cid]?.toMap() ?: emptyMap()
    }

    private fun trimDanmakuCache(
        currentCid: Long,
        cache: MutableMap<Int, List<DanmakuItem>>
    ) {
        while (cache.size > MAX_DANMAKU_SEGMENTS_PER_CID) {
            val oldest = cache.keys.minOrNull() ?: break
            cache.remove(oldest)
        }
        while (danmakuCache.size > MAX_DANMAKU_CID_CACHE) {
            val oldestCid = danmakuCache.keys.firstOrNull { it != currentCid } ?: break
            danmakuCache.remove(oldestCid)
        }
    }

    internal fun reportProgress(bound: BoundEpisode?, positionMs: Long, durationMs: Long) {
        if (bound == null || bound.aid == 0L || positionMs <= 0L) return
        val info = _uiState.value.videoInfo
        if (info != null && info.aid == bound.aid && durationMs > 0 && positionMs >= 5000) {
            recordRecent(RecentVideo(info.bvid, info.title, info.pic, info.owner.name,
                positionMs / 1000, durationMs / 1000, System.currentTimeMillis() / 1000))
        }
        preferences.report(
            bound.aid, bound.cid,
            (positionMs / 1000).coerceAtLeast(1),
            (durationMs / 1000).coerceAtLeast(0)
        )
    }

    private fun loadPlayUrlDash(bvid: String, cid: Long, request: Long) {
        viewModelScope.launch {
            val result = repository.getPlayUrlDash(bvid, cid)
            if (!requests.acceptsEpisode(request)) return@launch
            val media = result.getOrNull()?.let(::selectMedia)
            if (media == null) {
                failEpisode(result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: "没有可用的视频轨道，请重试")
                return@launch
            }
            qualities = media.qualities
            _uiState.value = _uiState.value.copy(
                videoUrl = media.url,
                availableQualities = media.qualities.options,
                currentQuality = media.qualities.options.firstOrNull(),
                dashVideo = media.video,
                dashAudio = media.audio,
                isLoading = false
            )
        }
    }

    private fun loadVideoShot(aid: Long, cid: Long, request: Long) {
        videoShotCache[cid]?.let { cached ->
            _uiState.value = _uiState.value.copy(videoShot = cached)
            return
        }
        viewModelScope.launch {
            repository.getVideoShot(aid, cid)
                .onSuccess { shot ->
                    if (!requests.acceptsEpisode(request)) return@onSuccess
                    videoShotCache[cid] = shot
                    if (videoShotCache.size > MAX_VIDEO_SHOT_CACHE) {
                        videoShotCache.remove(videoShotCache.keys.first())
                    }
                    if (_uiState.value.currentPage?.cid == cid) {
                        _uiState.value = _uiState.value.copy(videoShot = shot)
                    }
                }
        }
    }

    private fun loadSubtitles(aid: Long, cid: Long, request: Long) {
        viewModelScope.launch {
            val tracks = repository.getSubtitleTracks(aid, cid).getOrNull() ?: return@launch
            if (requests.acceptsEpisode(request)) {
                restoreSubtitles(tracks.sortedWith(compareBy<SubtitleTrack> { it.type }.thenBy { it.lan }))
            }
        }
    }

    private fun restoreSubtitles(tracks: List<SubtitleTrack>) {
        val state = _uiState.value
        val episode = state.episode ?: return
        val saved = preferences.subtitles(episode.aid, episode.cid)
        _uiState.value = state.copy(
            availableSubtitles = tracks,
            subtitleOffsetX = saved?.offsetX ?: 0f,
            subtitleOffsetY = saved?.offsetY ?: 0f
        )
        if (saved != null && saved.enabled) {
            tracks.find { it.lan == saved.lan }?.let { showSubtitle(it) }
        }
    }

    fun selectSubtitle(track: SubtitleTrack?) {
        if (track != null && track !in _uiState.value.availableSubtitles) return
        showSubtitle(track)
        saveSubtitleSettings()
    }

    private fun showSubtitle(track: SubtitleTrack?) {
        val request = requests.beginSubtitle()
        val localPlayback = _uiState.value.localFiles.isNotEmpty()
        _uiState.value = _uiState.value.copy(
            currentSubtitle = track,
            subtitleCues = track?.let { localCues[it.lan] }.orEmpty(),
            subtitleEnabled = track != null
        )
        if (track == null || localPlayback) return
        viewModelScope.launch {
            val body = repository.getSubtitleContent(track.subtitleUrl).getOrNull() ?: return@launch
            if (requests.acceptsSubtitle(request)) {
                _uiState.value = _uiState.value.copy(subtitleCues = body.body)
            }
        }
    }

    fun updateSubtitlePosition(offsetX: Float, offsetY: Float) {
        _uiState.value = _uiState.value.copy(subtitleOffsetX = offsetX, subtitleOffsetY = offsetY)
        saveSubtitleSettings()
    }

    private fun saveSubtitleSettings() {
        val state = _uiState.value
        val episode = state.episode ?: return
        if (episode.aid == 0L) return
        preferences.saveSubtitles(episode.aid, episode.cid, SubtitleSettings(
            state.currentSubtitle?.lan.orEmpty(), state.subtitleEnabled, state.subtitleOffsetX, state.subtitleOffsetY
        ))
    }

    companion object {
        /** 最多缓存多少个分 P 的缩略图信息。 */
        private const val MAX_VIDEO_SHOT_CACHE = 8

        /** 每个分 P 最多缓存多少段弹幕（一段 6 分钟）。 */
        private const val MAX_DANMAKU_SEGMENTS_PER_CID = 8

        /** 最多缓存多少个分 P 的弹幕。 */
        private const val MAX_DANMAKU_CID_CACHE = 3
    }
}
