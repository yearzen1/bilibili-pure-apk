package com.bilibili.pure.ui.player

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.data.danmaku.DanmakuFileCodec
import com.bilibili.pure.data.local.PlaybackProgressManager
import com.bilibili.pure.data.local.SubtitlePreference
import com.bilibili.pure.data.local.SubtitlePreferenceManager
import com.bilibili.pure.data.model.*
import com.bilibili.pure.data.download.DownloadManager
import com.bilibili.pure.data.repository.PlaybackRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val isDash: Boolean = false,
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
    private val repository: PlaybackRepository = PlaybackRepository(),
    private val playbackProgressManager: PlaybackProgressManager = PlaybackProgressManager(
        BilibiliApp.instance.getSharedPreferences("bili_prefs", Context.MODE_PRIVATE)
    ),
    private val subtitlePreferenceManager: SubtitlePreferenceManager = SubtitlePreferenceManager(
        BilibiliApp.instance.getSharedPreferences("bili_prefs", Context.MODE_PRIVATE)
    ),
) : ViewModel() {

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
        BilibiliApp.instance.flushProgress()
    }

    fun load(bvid: String, cid: Long? = null, source: PlaybackSource = PlaybackSource.ONLINE) {
        Log.d(BilibiliApp.TAG, "PlayerVM: load bvid=$bvid cid=$cid source=$source")
        val request = requests.beginEpisode()
        qualities = null
        _uiState.value = PlayerUiState()
        _danmakuSegments.value = emptyMap()
        viewModelScope.launch {
            if (source == PlaybackSource.LOCAL) {
                val completed = withContext(Dispatchers.IO) {
                    DownloadManager.getInstance(BilibiliApp.instance).getDownloads()
                        .filter { it.bvid == bvid && it.status == DownloadInfo.STATUS_COMPLETED }
                        .sortedBy { it.page }
                }
                if (!requests.acceptsEpisode(request)) return@launch
                val current = if (cid == null) completed.firstOrNull() else completed.find { it.cid == cid }
                if (current == null) {
                    _uiState.value = PlayerUiState(isLoading = false, error = "未找到本地下载")
                    return@launch
                }
                val pages = completed.map { VideoPage(it.cid, it.page, it.part, 0) }
                _uiState.value = PlayerUiState(
                    pages = pages,
                    title = current.title,
                    localFiles = completed.associate { it.cid to it.filePath },
                    localAid = completed.firstOrNull { it.aid != 0L }?.aid ?: 0L
                )
                selectPage(pages.first { it.cid == current.cid })
                return@launch
            }

            val result = repository.getVideoInfo(bvid)
            if (!requests.acceptsEpisode(request)) return@launch
            val info = result.getOrElse { e ->
                _uiState.value = PlayerUiState(isLoading = false, error = e.message ?: "加载失败")
                return@launch
            }
            val pages = info.pages.orEmpty().ifEmpty { listOf(VideoPage(info.cid, 1, "", 0)) }
            val lastCid = playbackProgressManager.lastCid(info.aid)
            val page = pages.find { it.cid == cid } ?: pages.find { it.cid == lastCid } ?: pages.first()
            _uiState.value = PlayerUiState(videoInfo = info, pages = pages, title = info.title)
            selectPage(page)
        }
    }

    fun selectPage(page: VideoPage) {
        val state = _uiState.value
        val localPath = state.localFiles[page.cid]
        if (localPath == null && state.videoInfo == null) return
        val request = requests.beginEpisode()
        qualities = null
        val loading = state.loadingEpisode(page)
        _uiState.value = loading
        if (localPath != null) {
            _danmakuSegments.value = emptyMap()
            viewModelScope.launch {
                val (ready, segments) = withContext(Dispatchers.IO) {
                    readLocalPage(loading, page, java.io.File(localPath))
                }
                if (!requests.acceptsEpisode(request)) return@launch
                _danmakuSegments.value = segments
                _uiState.value = ready
            }
            return
        }

        val info = state.videoInfo ?: return
        val resumeMs = (playbackProgressManager.load(info.aid, page.cid) ?: 0L) * 1000L
        _uiState.value = loading.copy(resumePositionMs = resumeMs)
        restoreDanmakuSegments(page.cid)
        loadPlayUrlDash(info.bvid, page.cid, request)
        loadSubtitles(info.aid, page.cid, request)
        loadVideoShot(info.aid, page.cid)
    }

    /** 首次播放和切换本地分 P 共用相同的文件读取流程，结果在主线程校验后发布。 */
    private fun readLocalPage(
        state: PlayerUiState,
        page: VideoPage,
        videoFile: java.io.File
    ): Pair<PlayerUiState, Map<Int, List<DanmakuItem>>> {
        if (!videoFile.isFile) {
            return state.copy(isLoading = false, error = "本地视频文件不存在") to emptyMap()
        }
        val (tracks, cues) = readLocalSubtitles(videoFile)
        val saved = subtitlePreferenceManager.load(state.localAid, page.cid)
        val current = tracks.find { saved?.enabled == true && it.lan == saved.lan }
        val resumeMs = (playbackProgressManager.load(state.localAid, page.cid) ?: 0L) * 1000L
        val ready = state.copy(
            videoUrl = "file://${videoFile.absolutePath}",
            isLoading = false,
            resumePositionMs = resumeMs,
            availableSubtitles = tracks,
            currentSubtitle = current,
            subtitleCues = current?.let { cues[it.lan] }.orEmpty(),
            subtitleEnabled = current != null,
            subtitleOffsetX = saved?.offsetX ?: 0f,
            subtitleOffsetY = saved?.offsetY ?: 0f
        )
        return ready to DanmakuFileCodec.readFrom(videoFile)
    }

    /** 本地字幕 sidecar 扫描；只做文件读取，调用方需在 IO 线程执行。 */
    private fun readLocalSubtitles(
        videoFile: java.io.File
    ): Pair<List<SubtitleTrack>, Map<String, List<SubtitleCue>>> {
        val dir = videoFile.parentFile
        if (dir == null || !dir.exists()) {
            return emptyList<SubtitleTrack>() to emptyMap()
        }
        val baseName = videoFile.nameWithoutExtension
        val tracks = mutableListOf<SubtitleTrack>()
        val cues = mutableMapOf<String, List<SubtitleCue>>()
        dir.listFiles()?.filter {
            DanmakuFileCodec.isSubtitleSidecar(it.name, videoFile.name)
        }?.forEach { f ->
            try {
                val body = com.google.gson.Gson().fromJson(f.readText(), SubtitleBody::class.java)
                val lang = f.name.removePrefix("${baseName}_").removeSuffix(".json")
                tracks.add(
                    SubtitleTrack(
                        id = lang.hashCode().toLong(),
                        lan = lang,
                        lanDoc = lang,
                        subtitleUrl = f.absolutePath,
                        type = 0,
                        aiStatus = 0
                    )
                )
                cues[lang] = body.body
            } catch (e: Exception) {
                Log.w(BilibiliApp.TAG, "Local subtitle parse failed: ${f.name}: ${e.message}")
            }
        }
        return tracks to cues
    }

    fun playbackFailed() {
        val state = _uiState.value
        if (state.videoUrl == null) return
        requests.beginEpisode()
        _uiState.value = state.copy(
            videoUrl = null, error = "播放失败，请检查网络或本地文件后重试"
        )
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

        Log.d(BilibiliApp.TAG, "PlayerVM: request danmaku aid=$aid cid=$cid index=$segmentIndex")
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

    fun reportProgress(aid: Long, cid: Long, progress: Long, duration: Long = 0L) {
        BilibiliApp.instance.reportProgress(aid, cid, progress)
        if (duration > 0) {
            playbackProgressManager.save(aid, cid, progress, duration)
        }
    }

    private fun loadPlayUrlDash(bvid: String, cid: Long, request: Long) {
        viewModelScope.launch {
            val result = repository.getPlayUrlDash(bvid, cid)
            if (!requests.acceptsEpisode(request)) return@launch
            val info = result.getOrElse { e ->
                _uiState.value = _uiState.value.copy(isLoading = false, error = e.message ?: "加载播放链接失败")
                return@launch
            }
            val available = VideoQualities(info)
            val quality = available.options.firstOrNull()
            val video = quality?.let(available::streamFor)
            val audio = info.dash?.audio?.firstOrNull() ?: info.dash?.flac?.audio
            val url = video?.getUrl() ?: info.durl?.firstOrNull()?.url?.takeIf { it.isNotBlank() }
            qualities = available
            _uiState.value = _uiState.value.copy(
                videoUrl = url,
                availableQualities = available.options,
                currentQuality = quality,
                dashVideo = video,
                dashAudio = audio.takeIf { video != null },
                isDash = video != null,
                isLoading = false,
                error = if (url == null) "无法获取播放链接" else null
            )
        }
    }

    private fun loadVideoShot(aid: Long, cid: Long) {
        videoShotCache[cid]?.let { cached ->
            _uiState.value = _uiState.value.copy(videoShot = cached)
            return
        }
        viewModelScope.launch {
            repository.getVideoShot(aid, cid)
                .onSuccess { shot ->
                    Log.d(BilibiliApp.TAG, "loadVideoShot: aid=$aid cid=$cid ${shot.frameTimesSec.size} frames, ${shot.spriteUrls.size} sheets")
                    videoShotCache[cid] = shot
                    if (videoShotCache.size > MAX_VIDEO_SHOT_CACHE) {
                        videoShotCache.remove(videoShotCache.keys.first())
                    }
                    if (_uiState.value.currentPage?.cid == cid) {
                        _uiState.value = _uiState.value.copy(videoShot = shot)
                    }
                }
                .onFailure { e -> Log.w(BilibiliApp.TAG, "loadVideoShot failed: ${e.message}") }
        }
    }

    private fun loadSubtitles(aid: Long, cid: Long, request: Long) {
        viewModelScope.launch {
            repository.getSubtitleTracks(aid, cid)
                .onSuccess { tracks ->
                    if (!requests.acceptsEpisode(request)) return@onSuccess
                    Log.d(BilibiliApp.TAG, "loadSubtitles: aid=$aid cid=$cid ${tracks.size} tracks")
                    val sortedTracks = tracks.sortedWith(
                        compareBy<SubtitleTrack> { it.type }.thenBy { it.lan }
                    )
                    _uiState.value = _uiState.value.copy(availableSubtitles = sortedTracks)

                    val saved = subtitlePreferenceManager.load(aid, cid)
                    Log.d(BilibiliApp.TAG, "loadSubtitles saved pref: aid=$aid cid=$cid saved=${saved?.let { "lan=${it.lan} en=${it.enabled} offX=${it.offsetX} offY=${it.offsetY}" } ?: "null"}")
                    if (saved != null) {
                        _uiState.value = _uiState.value.copy(
                            subtitleOffsetX = saved.offsetX,
                            subtitleOffsetY = saved.offsetY
                        )
                        if (saved.enabled && saved.lan.isNotBlank()) {
                            val matched = sortedTracks.find { it.lan == saved.lan }
                            if (matched != null) {
                                selectSubtitle(matched)
                            }
                        }
                    }
                }
                .onFailure { e ->
                    Log.e(BilibiliApp.TAG, "loadSubtitles failed", e)
                }
        }
    }

    fun selectSubtitle(track: SubtitleTrack?) {
        if (track != null && track !in _uiState.value.availableSubtitles) return
        val aid = _uiState.value.videoInfo?.aid ?: _uiState.value.localAid
        val cid = _uiState.value.currentPage?.cid ?: return
        Log.d(BilibiliApp.TAG, "selectSubtitle: track=${track?.lan} aid=$aid cid=$cid isLocal=${_uiState.value.videoInfo==null}")

        val request = requests.beginSubtitle()
        if (track == null) {
            _uiState.value = _uiState.value.copy(
                currentSubtitle = null,
                subtitleCues = emptyList(),
                subtitleEnabled = false
            )
            if (aid != 0L) {
                Log.d(BilibiliApp.TAG, "selectSubtitle DISABLE: aid=$aid cid=$cid")
                subtitlePreferenceManager.save(aid, cid, SubtitlePreference(
                    lan = "", enabled = false,
                    offsetX = _uiState.value.subtitleOffsetX,
                    offsetY = _uiState.value.subtitleOffsetY
                ))
            }
            return
        }

        _uiState.value = _uiState.value.copy(
            currentSubtitle = track,
            subtitleCues = emptyList(),
            subtitleEnabled = true
        )
        if (aid != 0L) {
            Log.d(BilibiliApp.TAG, "selectSubtitle SAVE: aid=$aid cid=$cid lan=${track.lan} enabled=true")
            subtitlePreferenceManager.save(aid, cid, SubtitlePreference(
                lan = track.lan, enabled = true,
                offsetX = _uiState.value.subtitleOffsetX,
                offsetY = _uiState.value.subtitleOffsetY
            ))
        }

        viewModelScope.launch {
            try {
                val body = if (track.subtitleUrl.startsWith("/")) {
                    withContext(Dispatchers.IO) {
                        val file = java.io.File(track.subtitleUrl)
                        if (file.exists()) {
                            com.google.gson.Gson().fromJson(file.readText(), SubtitleBody::class.java)
                        } else null
                    }
                } else {
                    repository.getSubtitleContent(track.subtitleUrl).getOrNull()
                }
                if (body != null && requests.acceptsSubtitle(request)) {
                    Log.d(BilibiliApp.TAG, "selectSubtitle: ${body.body.size} cues")
                    _uiState.value = _uiState.value.copy(subtitleCues = body.body)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e(BilibiliApp.TAG, "selectSubtitle failed", e)
            }
        }
    }

    fun toggleSubtitle() {
        val aid = _uiState.value.videoInfo?.aid ?: _uiState.value.localAid
        val cid = _uiState.value.currentPage?.cid ?: return
        val current = _uiState.value.currentSubtitle
        val enabled = _uiState.value.subtitleEnabled

        if (current == null) {
            val firstTrack = _uiState.value.availableSubtitles.firstOrNull()
            if (firstTrack != null) {
                selectSubtitle(firstTrack)
            }
        } else {
            val newEnabled = !enabled
            Log.d(BilibiliApp.TAG, "toggleSubtitle: aid=$aid cid=$cid current=${current.lan} enabled=$enabled -> newEnabled=$newEnabled")
            _uiState.value = _uiState.value.copy(subtitleEnabled = newEnabled)
            subtitlePreferenceManager.save(aid, cid, SubtitlePreference(
                lan = current.lan, enabled = newEnabled,
                offsetX = _uiState.value.subtitleOffsetX,
                offsetY = _uiState.value.subtitleOffsetY
            ))
        }
    }

    fun updateSubtitlePosition(offsetX: Float, offsetY: Float) {
        val aid = _uiState.value.videoInfo?.aid ?: _uiState.value.localAid
        val cid = _uiState.value.currentPage?.cid
        Log.d(BilibiliApp.TAG, "updateSubtitlePosition: aid=$aid cid=$cid offX=$offsetX offY=$offsetY")
        _uiState.value = _uiState.value.copy(
            subtitleOffsetX = offsetX,
            subtitleOffsetY = offsetY
        )
        if (cid != null && aid != 0L) {
            val current = _uiState.value.currentSubtitle
            subtitlePreferenceManager.save(aid, cid, SubtitlePreference(
                lan = current?.lan ?: "",
                enabled = _uiState.value.subtitleEnabled,
                offsetX = offsetX,
                offsetY = offsetY
            ))
        }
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
