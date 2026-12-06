package com.bilibili.pure.ui.player

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.danmaku.DanmakuFileCodec
import com.bilibili.pure.data.local.PendingReportLogic
import com.bilibili.pure.data.local.PendingReportManager
import com.bilibili.pure.data.local.PlaybackProgressManager
import com.bilibili.pure.data.local.QueueAction
import com.bilibili.pure.data.local.SubtitlePreference
import com.bilibili.pure.data.local.SubtitlePreferenceManager
import com.bilibili.pure.data.model.*
import com.bilibili.pure.data.download.DownloadManager
import com.bilibili.pure.data.repository.BilibiliRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PlaybackSource { ONLINE, LOCAL }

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
    private val repository: BilibiliRepository = BilibiliRepository(),
    private val playbackProgressManager: PlaybackProgressManager = PlaybackProgressManager(
        BilibiliApp.instance.getSharedPreferences("bili_prefs", Context.MODE_PRIVATE)
    ),
    private val subtitlePreferenceManager: SubtitlePreferenceManager = SubtitlePreferenceManager(
        BilibiliApp.instance.getSharedPreferences("bili_prefs", Context.MODE_PRIVATE)
    ),
    private val pendingReportManager: PendingReportManager = PendingReportManager(
        BilibiliApp.instance.getSharedPreferences("bili_prefs", Context.MODE_PRIVATE)
    )
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var cachedDashData: DashData? = null

    /** 进度条缩略图按 cid 缓存，切换画质不重复请求。 */
    private val videoShotCache = mutableMapOf<Long, VideoShot>()

    private val _danmakuSegments = MutableStateFlow<Map<Int, List<DanmakuItem>>>(emptyMap())
    val danmakuSegments: StateFlow<Map<Int, List<DanmakuItem>>> = _danmakuSegments.asStateFlow()

    private val danmakuCache = mutableMapOf<Long, MutableMap<Int, List<DanmakuItem>>>()
    private val danmakuLoading = mutableSetOf<Pair<Long, Int>>()

    init {
        viewModelScope.launch { repository.flushPendingReports(pendingReportManager) }
    }

    fun load(bvid: String, cid: Long? = null, source: PlaybackSource = PlaybackSource.ONLINE) {
        Log.d(BilibiliApp.TAG, "PlayerVM: load bvid=$bvid cid=$cid source=$source")
        _danmakuSegments.value = emptyMap()
        viewModelScope.launch {
            if (source == PlaybackSource.LOCAL) {
                // 下载会话：只查「已完成」的下载记录，离线可活；不碰网络
                val completed = DownloadManager.getInstance(BilibiliApp.instance)
                    .getDownloads()
                    .filter { it.bvid == bvid && it.status == DownloadInfo.STATUS_COMPLETED }
                    .sortedBy { it.page }
                if (completed.isEmpty()) {
                    _uiState.value = PlayerUiState(isLoading = false, error = "未找到本地下载")
                    return@launch
                }
                val pages = completed.map { VideoPage(cid = it.cid, page = it.page, part = it.part, duration = 0) }
                val current = completed.find { it.cid == cid } ?: completed.first()
                val currentPage = pages.find { it.cid == current.cid } ?: pages.first()
                val localFiles = completed.associate { it.cid to it.filePath }

                // Load local subtitles
                val videoFile = java.io.File(current.filePath)
                val dir = videoFile.parentFile
                val baseName = videoFile.nameWithoutExtension
                val subTracks = mutableListOf<SubtitleTrack>()
                val subCuesMap = mutableMapOf<String, List<SubtitleCue>>()
                if (dir != null && dir.exists()) {
                    dir.listFiles()?.filter {
                        DanmakuFileCodec.isSubtitleSidecar(it.name, videoFile.name)
                    }?.forEach { f ->
                        try {
                            val json = f.readText()
                            val body = com.google.gson.Gson().fromJson(json, SubtitleBody::class.java)
                            val lang = f.name.removePrefix("${baseName}_").removeSuffix(".json")
                            val track = SubtitleTrack(
                                id = lang.hashCode().toLong(),
                                lan = lang,
                                lanDoc = lang,
                                subtitleUrl = f.absolutePath,
                                type = 0,
                                aiStatus = 0
                            )
                            subTracks.add(track)
                            subCuesMap[lang] = body.body
                        } catch (e: Exception) {
                            Log.w(BilibiliApp.TAG, "Local subtitle parse failed: ${f.name}: ${e.message}")
                        }
                    }
                }

                val localDanmaku = DanmakuFileCodec.readFrom(videoFile)
                _danmakuSegments.value = localDanmaku
                if (localDanmaku.isNotEmpty()) {
                    Log.d(
                        BilibiliApp.TAG,
                        "LOCAL danmaku loaded: ${localDanmaku.size} segments, " +
                            "${localDanmaku.values.sumOf { it.size }} items"
                    )
                }

                val aid = current.aid
                val resumeMs = (playbackProgressManager.load(aid, current.cid) ?: 0L) * 1000L

                val savedSub = subtitlePreferenceManager.load(aid, current.cid)
                Log.d(BilibiliApp.TAG, "LOCAL load: aid=$aid cid=${current.cid} resumeMs=$resumeMs savedSub=${savedSub?.let { "lan=${it.lan} en=${it.enabled} offX=${it.offsetX} offY=${it.offsetY}" } ?: "null"}")
                var enabled = false
                var currentSub: SubtitleTrack? = null
                var cues = emptyList<SubtitleCue>()
                if (savedSub != null && savedSub.enabled && savedSub.lan.isNotBlank()) {
                    val matched = subTracks.find { it.lan == savedSub.lan }
                    if (matched != null) {
                        currentSub = matched
                        enabled = true
                        cues = subCuesMap[matched.lan] ?: emptyList()
                    }
                }

                _uiState.value = PlayerUiState(
                    isLoading = false,
                    videoUrl = "file://${current.filePath}",
                    pages = pages,
                    currentPage = currentPage,
                    title = completed.first().title,
                    isDash = false,
                    localFiles = localFiles,
                    localAid = aid,
                    availableSubtitles = subTracks,
                    currentSubtitle = currentSub,
                    subtitleCues = cues,
                    subtitleEnabled = enabled,
                    subtitleOffsetX = savedSub?.offsetX ?: 0f,
                    subtitleOffsetY = savedSub?.offsetY ?: 0f,
                    resumePositionMs = resumeMs
                )
                Log.d(BilibiliApp.TAG, "LOCAL load result: enabled=$enabled currentSub=${currentSub?.lan} subtitleEnabled=$enabled subTracks=${subTracks.size}")
                if (subTracks.isNotEmpty()) {
                    Log.d(BilibiliApp.TAG, "Local subtitles loaded: ${subTracks.size} tracks")
                }
                return@launch
            }

            // 在线会话：纯联网，localFiles 留空（不混本地文件）
            _uiState.value = PlayerUiState(isLoading = true)

            repository.getVideoInfo(bvid)
                .onSuccess { info ->
                val pages = info.pages?.ifEmpty {
                    listOf(VideoPage(info.cid, 1, "", info.pages?.firstOrNull()?.duration ?: 0))
                } ?: listOf(VideoPage(info.cid, 1, "", 0))

                val firstPage = pages.first()

                val lastPageCid = playbackProgressManager.lastCid(info.aid)
                val startPage = cid?.let { pages.find { p -> p.cid == cid } }
                    ?: lastPageCid?.let { pages.find { p -> p.cid == it } }
                    ?: firstPage

                val resumeMs = (playbackProgressManager.load(info.aid, startPage.cid) ?: 0L) * 1000L

                _uiState.value = _uiState.value.copy(
                    videoInfo = info,
                    pages = pages,
                    currentPage = startPage,
                    title = info.title,
                    resumePositionMs = resumeMs,
                    localFiles = emptyMap()
                )
                restoreDanmakuSegments(startPage.cid)
                Log.d(BilibiliApp.TAG, "PlayerVM: resume aid=${info.aid} -> pageCid=${startPage.cid} resumeMs=${resumeMs}")
                loadPlayUrlDash(bvid, startPage.cid)
                loadSubtitles(info.aid, startPage.cid)
                loadVideoShot(info.aid, startPage.cid)
            }
            .onFailure { e ->
                Log.e(BilibiliApp.TAG, "PlayerVM: load failed", e)
                _uiState.value = PlayerUiState(isLoading = false, error = e.message ?: "加载失败")
            }
        }
    }

    fun selectPage(page: VideoPage) {
        // 本地已下载的分 P：直接切本地文件，不联网
        val localPath = _uiState.value.localFiles[page.cid]
        if (localPath != null) {
            Log.d(BilibiliApp.TAG, "PlayerVM: selectPage local page=${page.page} cid=${page.cid}")
            // Load subtitles for the new page
            val videoFile = java.io.File(localPath)
            val dir = videoFile.parentFile
            val baseName = videoFile.nameWithoutExtension
            val subTracks = mutableListOf<SubtitleTrack>()
            val subCuesMap = mutableMapOf<String, List<SubtitleCue>>()
            if (dir != null && dir.exists()) {
                dir.listFiles()?.filter {
                    DanmakuFileCodec.isSubtitleSidecar(it.name, videoFile.name)
                }?.forEach { f ->
                    try {
                        val json = f.readText()
                        val body = com.google.gson.Gson().fromJson(json, SubtitleBody::class.java)
                        val lang = f.name.removePrefix("${baseName}_").removeSuffix(".json")
                        val track = SubtitleTrack(
                            id = lang.hashCode().toLong(),
                            lan = lang,
                            lanDoc = lang,
                            subtitleUrl = f.absolutePath,
                            type = 0,
                            aiStatus = 0
                        )
                        subTracks.add(track)
                        subCuesMap[lang] = body.body
                    } catch (e: Exception) {
                        Log.w(BilibiliApp.TAG, "Local subtitle parse failed: ${f.name}: ${e.message}")
                    }
                }
            }

            val completed = DownloadManager.getInstance(BilibiliApp.instance)
                .getDownloads()
                .filter { it.bvid == _uiState.value.currentPage?.let { p -> 
                    DownloadManager.getInstance(BilibiliApp.instance).getDownloads().find { it.cid == p.cid }?.bvid 
                } && it.status == DownloadInfo.STATUS_COMPLETED }
            val downloadInfo = completed.find { it.cid == page.cid }
            val aid = downloadInfo?.aid ?: _uiState.value.localAid
            val resumeMs = (playbackProgressManager.load(aid, page.cid) ?: 0L) * 1000L

            val savedSub = subtitlePreferenceManager.load(aid, page.cid)
            Log.d(BilibiliApp.TAG, "selectPage LOCAL: aid=$aid cid=${page.cid} resumeMs=$resumeMs savedSub=${savedSub?.let { "lan=${it.lan} en=${it.enabled} offX=${it.offsetX} offY=${it.offsetY}" } ?: "null"}")
            var enabled = false
            var currentSub: SubtitleTrack? = null
            var cues = emptyList<SubtitleCue>()
            if (savedSub != null && savedSub.enabled && savedSub.lan.isNotBlank()) {
                val matched = subTracks.find { it.lan == savedSub.lan }
                if (matched != null) {
                    currentSub = matched
                    enabled = true
                    cues = subCuesMap[matched.lan] ?: emptyList()
                }
            }

            _uiState.value = _uiState.value.copy(
                currentPage = page,
                videoUrl = "file://$localPath",
                isDash = false,
                isLoading = false,
                resumePositionMs = resumeMs,
                localAid = aid,
                availableSubtitles = subTracks,
                currentSubtitle = currentSub,
                subtitleCues = cues,
                subtitleEnabled = enabled,
                subtitleOffsetX = savedSub?.offsetX ?: 0f,
                subtitleOffsetY = savedSub?.offsetY ?: 0f,
                videoShot = null
            )
            val localDanmaku = DanmakuFileCodec.readFrom(videoFile)
            _danmakuSegments.value = localDanmaku
            if (localDanmaku.isNotEmpty()) {
                Log.d(
                    BilibiliApp.TAG,
                    "selectPage LOCAL danmaku loaded: ${localDanmaku.size} segments, " +
                        "${localDanmaku.values.sumOf { it.size }} items"
                )
            }
            Log.d(BilibiliApp.TAG, "selectPage LOCAL result: enabled=$enabled currentSub=${currentSub?.lan} subtitleEnabled=$enabled subTracks=${subTracks.size}")
            return
        }

        val info = _uiState.value.videoInfo ?: return
        val bvid = info.bvid
        Log.d(BilibiliApp.TAG, "PlayerVM: selectPage page=${page.page} cid=${page.cid} part=${page.part}")

        // Resume this page's own progress (never inherit the previous page's position).
        val resumeMs = (playbackProgressManager.load(info.aid, page.cid) ?: 0L) * 1000L

        _uiState.value = _uiState.value.copy(
            currentPage = page,
            resumePositionMs = resumeMs,
            isLoading = true,
            videoUrl = null,
            videoShot = null
        )
        restoreDanmakuSegments(page.cid)
        loadPlayUrlDash(bvid, page.cid)
        loadVideoShot(info.aid, page.cid)
    }

    fun selectQuality(quality: QualityOption) {
        val bvid = _uiState.value.videoInfo?.bvid ?: return
        val cid = _uiState.value.currentPage?.cid ?: return
        if (quality.quality == _uiState.value.currentQuality?.quality) return
        Log.d(BilibiliApp.TAG, "PlayerVM: selectQuality qn=${quality.quality} desc=${quality.description}")

        val dash = cachedDashData ?: return
        val videoStream = pickVideoStream(dash.video, quality.quality) ?: return
        val audioStream = dash.audio?.firstOrNull() ?: dash.flac?.audio

        val url = videoStream.getUrl()
        _uiState.value = _uiState.value.copy(
            currentQuality = quality,
            videoUrl = url,
            dashVideo = videoStream,
            dashAudio = audioStream,
            isDash = true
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
        val loggedIn = BilibiliApi.loginCookies.isNotBlank()
        if (loggedIn) {
            viewModelScope.launch {
                // NonCancellable: exit-time reports must survive viewModelScope cancellation.
                val result = withContext(NonCancellable) {
                    repository.reportProgress(aid, cid, progress)
                }
                when (PendingReportLogic.queueAction(loggedIn = true, reportSuccess = result.isSuccess)) {
                    QueueAction.REMOVE -> pendingReportManager.remove(aid, cid)
                    QueueAction.ADD -> pendingReportManager.add(aid, cid, progress)
                    QueueAction.NONE -> {}
                }
            }
        }
        if (duration > 0) {
            playbackProgressManager.save(aid, cid, progress, duration)
        }
    }

    private fun loadPlayUrlDash(bvid: String, cid: Long) {
        viewModelScope.launch {
            repository.getPlayUrlDash(bvid, cid)
                .onSuccess { playUrlInfo ->
                    Log.d(BilibiliApp.TAG, "PlayerVM: dash loaded, accept=${playUrlInfo.accept_quality}")
                    val dash = playUrlInfo.dash
                    if (dash != null) {
                        cachedDashData = dash

                        val qualities = buildQualityList(playUrlInfo)
                        val defaultQuality = qualities.firstOrNull()

                        val videoStream = defaultQuality?.let { pickVideoStream(dash.video, it.quality) }
                        val audioStream = dash.audio?.firstOrNull() ?: dash.flac?.audio

                        val videoUrl = videoStream?.getUrl()

                        _uiState.value = _uiState.value.copy(
                            videoUrl = videoUrl,
                            availableQualities = qualities,
                            currentQuality = defaultQuality,
                            dashVideo = videoStream,
                            dashAudio = audioStream,
                            isDash = true,
                            isLoading = false
                        )
                        Log.d(BilibiliApp.TAG, "PlayerVM: default quality=${defaultQuality?.description} videoUrl=${videoUrl?.take(80)}")
                    } else {
                        val url = playUrlInfo.durl?.firstOrNull()?.url
                        if (url != null) {
                            _uiState.value = _uiState.value.copy(
                                videoUrl = url,
                                isDash = false,
                                isLoading = false
                            )
                        } else {
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                error = "无法获取播放链接"
                            )
                        }
                    }
                }
                .onFailure { e ->
                    Log.e(BilibiliApp.TAG, "PlayerVM: loadPlayUrlDash failed", e)
                    _uiState.value = _uiState.value.copy(isLoading = false, error = e.message ?: "加载播放链接失败")
                }
        }
    }

    private fun buildQualityList(playUrlInfo: PlayUrlInfo): List<QualityOption> {
        val acceptQuality = playUrlInfo.accept_quality ?: return emptyList()
        val acceptDesc = playUrlInfo.accept_description ?: return emptyList()

        return acceptQuality.zip(acceptDesc).map { (q, desc) ->
            QualityOption(quality = q, description = desc)
        }
    }

    private fun pickVideoStream(videos: List<DashStream>?, targetQuality: Int): DashStream? {
        if (videos.isNullOrEmpty()) return null

        val matching = videos.filter { it.id == targetQuality }
        if (matching.isNotEmpty()) {
            return matching.minByOrNull { it.bandwidth } ?: matching.first()
        }

        val lower = videos.filter { it.id < targetQuality }
        if (lower.isNotEmpty()) {
            return lower.maxByOrNull { it.id } ?: lower.first()
        }

        return videos.minByOrNull { it.id }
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

    private fun loadSubtitles(aid: Long, cid: Long) {
        viewModelScope.launch {
            repository.getSubtitleTracks(aid, cid)
                .onSuccess { tracks ->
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
        val aid = _uiState.value.videoInfo?.aid ?: _uiState.value.localAid ?: 0L
        val cid = _uiState.value.currentPage?.cid ?: return
        Log.d(BilibiliApp.TAG, "selectSubtitle: track=${track?.lan} aid=$aid cid=$cid isLocal=${_uiState.value.videoInfo==null}")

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
                    // Local file
                    val file = java.io.File(track.subtitleUrl)
                    if (file.exists()) {
                        com.google.gson.Gson().fromJson(file.readText(), SubtitleBody::class.java)
                    } else null
                } else {
                    repository.getSubtitleContent(track.subtitleUrl).getOrNull()
                }
                if (body != null) {
                    Log.d(BilibiliApp.TAG, "selectSubtitle: ${body.body.size} cues")
                    _uiState.value = _uiState.value.copy(subtitleCues = body.body)
                }
            } catch (e: Exception) {
                Log.e(BilibiliApp.TAG, "selectSubtitle failed", e)
            }
        }
    }

    fun toggleSubtitle() {
        val aid = _uiState.value.videoInfo?.aid ?: _uiState.value.localAid ?: return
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
        if (aid != null && cid != null && aid != 0L) {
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
