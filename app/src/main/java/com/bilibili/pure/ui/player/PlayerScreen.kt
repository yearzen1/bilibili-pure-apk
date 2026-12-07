package com.bilibili.pure.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.util.Log
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.media.AudioManager
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TimeBar
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.BuildConfig
import com.bilibili.pure.R
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.local.AppSettings
import com.bilibili.pure.data.local.WifiMonitor
import com.bilibili.pure.data.model.DanmakuItem
import com.bilibili.pure.data.model.QualityOption
import com.bilibili.pure.ui.player.danmaku.DanmakuLayout
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    bvid: String,
    onBack: () -> Unit,
    vm: PlayerViewModel = viewModel(),
    startCid: Long? = null,
    source: PlaybackSource = PlaybackSource.ONLINE
) {
    val uiState by vm.uiState.collectAsState()
    val danmakuSegments by vm.danmakuSegments.collectAsState()
    val context = LocalContext.current
    var isFullscreen by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var hasAudioTracks by remember { mutableStateOf(false) }
    var isPlayWhenReady by remember { mutableStateOf(true) }
    var playbackState by remember { mutableIntStateOf(Player.STATE_IDLE) }
    var lastPreparedCid by remember { mutableStateOf<Long?>(null) }
    var isWifi by remember { mutableStateOf(AppSettings.isWifiConnected(context)) }

    LaunchedEffect(bvid, startCid, source) {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "PlayerScreen: entering bvid=$bvid cid=$startCid source=$source")
        if (bvid.isNotBlank()) {
            vm.load(bvid, startCid, source)
        }
    }

    val networkFactory = remember {
        OkHttpDataSource.Factory(BilibiliApi.httpClient)
    }
    val dataSourceFactory = remember {
        DefaultDataSource.Factory(context, networkFactory)
    }

    val buildMediaSource: (PlayerUiState) -> MediaSource = { st ->
        val dashVideo = st.dashVideo
        if (st.isDash && dashVideo != null) {
            val videoMediaItem = MediaItem.fromUri(dashVideo.getUrl())
            val audioMediaItem = st.dashAudio?.let { MediaItem.fromUri(it.getUrl()) }
            val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(videoMediaItem)
            val audioSource = audioMediaItem?.let {
                ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(it)
            }
            if (audioSource != null) {
                androidx.media3.exoplayer.source.MergingMediaSource(videoSource, audioSource)
            } else {
                videoSource
            }
        } else {
            ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(st.videoUrl ?: ""))
        }
    }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
            repeatMode = Player.REPEAT_MODE_OFF
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    val s = when (state) {
                        Player.STATE_IDLE -> "IDLE"
                        Player.STATE_BUFFERING -> "BUFFERING"
                        Player.STATE_READY -> "READY"
                        Player.STATE_ENDED -> "ENDED"
                        else -> "UNKNOWN"
                    }
                    Log.d(BilibiliApp.TAG, "Player: state=$s")
                    playbackState = state

                    if (state == Player.STATE_ENDED) {
                        val st = vm.uiState.value
                        if (!st.isLoading) {
                            val currentIdx = st.pages.indexOfFirst { it.cid == st.currentPage?.cid }
                            val nextPage = if (currentIdx in 0 until st.pages.size - 1) {
                                st.pages[currentIdx + 1]
                            } else {
                                null
                            }
                            val aid = st.videoInfo?.aid ?: st.localAid
                            val cid = st.currentPage?.cid
                            if (aid != 0L && cid != null && this@apply.currentPosition > 0) {
                                val progressSec = (this@apply.currentPosition / 1000).coerceAtLeast(1)
                                val durationSec = (this@apply.duration / 1000).coerceAtLeast(0)
                                Log.d(BilibiliApp.TAG, "ENDED REPORT: aid=$aid cid=$cid pos=$progressSec dur=$durationSec nextPage=${nextPage?.page} isLocal=${st.videoInfo==null}")
                                vm.reportProgress(aid, cid, progressSec, durationSec)
                            }
                            if (nextPage != null) {
                                vm.selectPage(nextPage)
                            }
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    Log.e(BilibiliApp.TAG, "Player: error=${error.message}", error)
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    Log.d(BilibiliApp.TAG, "Player: isPlaying=$isPlaying")
                    playing = isPlaying
                }

                override fun onTracksChanged(tracks: Tracks) {
                    hasAudioTracks = tracks.groups.any {
                        it.type == C.TRACK_TYPE_AUDIO && it.isSupported
                    }
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    isPlayWhenReady = playWhenReady
                }
            })
        }
    }

    val speedCtl = remember { SpeedController(player) }

    val pausedByWifi = remember { mutableStateOf(false) }
    var confirmMobileResumePlay by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        WifiMonitor.wifiLost.collect {
            isWifi = false
            if (AppSettings.wifiOnlyPlayback && vm.uiState.value.localFiles.isEmpty() && player.playWhenReady) {
                pausedByWifi.value = true
                player.pause()
                android.widget.Toast.makeText(context, "WiFi已断开，播放已暂停", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        WifiMonitor.wifiRestored.collect {
            isWifi = true
            if (pausedByWifi.value) {
                val seekMs = player.currentPosition.coerceAtLeast(0)
                pausedByWifi.value = false
                if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "PlayerScreen: wifi restored, reloading at ${seekMs}ms")
                player.setMediaSource(buildMediaSource(vm.uiState.value), seekMs)
                player.prepare()
                player.play()
                android.widget.Toast.makeText(context, "WiFi已恢复，继续播放", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val aid = uiState.videoInfo?.aid ?: uiState.localAid
            val cid = uiState.currentPage?.cid
            if (aid != 0L && cid != null && player.currentPosition > 0) {
                val progressSec = (player.currentPosition / 1000).coerceAtLeast(1)
                val durationSec = (player.duration / 1000).coerceAtLeast(0)
                Log.d(BilibiliApp.TAG, "onDispose REPORT: aid=$aid cid=$cid pos=$progressSec dur=$durationSec isLocal=${uiState.videoInfo==null}")
                vm.reportProgress(aid, cid, progressSec, durationSec)
            }
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "PlayerScreen: releasing player")
            player.run {
                playWhenReady = false
                stop()
                release()
            }
            if (isFullscreen) {
                val activity = context as? Activity
                if (activity != null) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        activity.window.insetsController?.show(android.view.WindowInsets.Type.systemBars())
                    } else {
                        @Suppress("DEPRECATION")
                        activity.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
                    }
                }
            }
        }
    }

    LaunchedEffect(uiState.videoUrl) {
        uiState.videoUrl?.let { url ->
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "PlayerScreen: preparing media url=${url.take(80)}... isDash=${uiState.isDash}")

            val pageChanged = lastPreparedCid != uiState.currentPage?.cid
            val currentPosition = if (pageChanged) {
                uiState.resumePositionMs
            } else {
                player.currentPosition
            }

            val mediaSource: MediaSource = buildMediaSource(uiState)

            player.setMediaSource(mediaSource)
            player.prepare()
            lastPreparedCid = uiState.currentPage?.cid

            if (currentPosition > 0) {
                val seekMs = currentPosition
                Log.d(BilibiliApp.TAG, "PlayerScreen: will seek to ${seekMs}ms on ready")
                val listener = object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_READY) {
                            player.seekTo(seekMs)
                            player.removeListener(this)
                        }
                    }
                }
                player.addListener(listener)
            }
        }
    }

    LaunchedEffect(playing, uiState.videoInfo?.aid, uiState.localAid, uiState.currentPage?.cid) {
        val aid = uiState.videoInfo?.aid ?: uiState.localAid ?: return@LaunchedEffect
        val cid = uiState.currentPage?.cid ?: return@LaunchedEffect
        if (aid == 0L) return@LaunchedEffect
        if (playing) {
            delay(30_000)
            while (true) {
                val progressSec = (player.currentPosition / 1000).coerceAtLeast(1)
                val durationSec = (player.duration / 1000).coerceAtLeast(0)
                Log.d(BilibiliApp.TAG, "periodic REPORT: aid=$aid cid=$cid pos=$progressSec dur=$durationSec playing=$playing isLocal=${uiState.videoInfo==null}")
                vm.reportProgress(aid, cid, progressSec, durationSec)
                delay(30_000)
            }
        } else if (player.currentPosition > 0) {
            val progressSec = (player.currentPosition / 1000).coerceAtLeast(1)
            val durationSec = (player.duration / 1000).coerceAtLeast(0)
            Log.d(BilibiliApp.TAG, "pause REPORT: aid=$aid cid=$cid pos=$progressSec dur=$durationSec isLocal=${uiState.videoInfo==null}")
            vm.reportProgress(aid, cid, progressSec, durationSec)
        }
    }

    fun toggleFullscreen() {
        isFullscreen = !isFullscreen
    }

    LaunchedEffect(isFullscreen) {
        val activity = context as? Activity ?: return@LaunchedEffect
        if (isFullscreen) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                activity.window.insetsController?.hide(android.view.WindowInsets.Type.systemBars())
                activity.window.insetsController?.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                @Suppress("DEPRECATION")
                activity.window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                )
            }
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                activity.window.insetsController?.show(android.view.WindowInsets.Type.systemBars())
            } else {
                @Suppress("DEPRECATION")
                activity.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    val keepScreenOn = shouldKeepScreenOn(
        enabled = AppSettings.keepScreenOnWhilePlaying,
        playWhenReady = isPlayWhenReady,
        playbackState = playbackState
    )

    LaunchedEffect(keepScreenOn) {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "Player: keepScreenOn=$keepScreenOn")
    }

    if (isFullscreen) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            PlayerContent(
                uiState = uiState,
                player = player,
                speedCtl = speedCtl,
                onFullscreenToggle = { toggleFullscreen() },
                onQualitySelected = { vm.selectQuality(it) },
                onSubtitleSelected = { vm.selectSubtitle(it) },
                onSubtitlePositionChanged = { x, y -> vm.updateSubtitlePosition(x, y) },
                isFullscreen = true,
                onBack = onBack,
                isPausedByWifi = { pausedByWifi.value },
                onMobileResumePlayRequested = { confirmMobileResumePlay = true },
                isWifi = isWifi,
                keepScreenOn = keepScreenOn,
                isPlaying = playing,
                hasAudioTracks = hasAudioTracks,
                danmakuSegments = danmakuSegments,
                onDanmakuSegmentRequested = { vm.requestDanmakuSegment(it) }
            )
        }
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        SelectionContainer {
                            Text(
                                text = if (uiState.pages.size > 1) "${uiState.title} (${uiState.currentPage?.page ?: 1}/${uiState.pages.size})"
                                       else if (uiState.title.isNotEmpty()) uiState.title
                                       else "播放",
                                maxLines = 1
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            onBack()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    PlayerContent(
                        uiState = uiState,
                        player = player,
                        speedCtl = speedCtl,
                        onFullscreenToggle = { toggleFullscreen() },
                        onQualitySelected = { vm.selectQuality(it) },
                        onSubtitleSelected = { vm.selectSubtitle(it) },
                        onSubtitlePositionChanged = { x, y -> vm.updateSubtitlePosition(x, y) },
                        isFullscreen = false,
                        onBack = onBack,
                        isPausedByWifi = { pausedByWifi.value },
                        onMobileResumePlayRequested = { confirmMobileResumePlay = true },
                        isWifi = isWifi,
                        keepScreenOn = keepScreenOn,
                        isPlaying = playing,
                        hasAudioTracks = hasAudioTracks,
                        danmakuSegments = danmakuSegments,
                        onDanmakuSegmentRequested = { vm.requestDanmakuSegment(it) }
                    )
                }

                if (uiState.pages.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.pages.forEach { page ->
                            val selected = page.cid == uiState.currentPage?.cid
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        val aid = uiState.videoInfo?.aid
                                        val cid = uiState.currentPage?.cid
                                        if (aid != null && cid != null && player.currentPosition > 0) {
                                            vm.reportProgress(aid, cid, (player.currentPosition / 1000).coerceAtLeast(1), (player.duration / 1000).coerceAtLeast(0))
                                        }
                                        vm.selectPage(page)
                                    }
                                },
                                label = {
                                    Text(
                                        if (page.part.isNotEmpty()) page.part
                                        else "P${page.page}"
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmMobileResumePlay) {
        AlertDialog(
            onDismissRequest = { confirmMobileResumePlay = false },
            title = { Text("移动网络播放") },
            text = { Text("当前为移动网络，继续播放将消耗流量，是否继续？") },
            confirmButton = {
                TextButton(onClick = {
                    confirmMobileResumePlay = false
                    pausedByWifi.value = false
                    player.play()
                }) {
                    Text("继续")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmMobileResumePlay = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun PlayerContent(
    uiState: com.bilibili.pure.ui.player.PlayerUiState,
    player: Player,
    speedCtl: SpeedController,
    onFullscreenToggle: () -> Unit,
    onQualitySelected: (QualityOption) -> Unit,
    onSubtitleSelected: (com.bilibili.pure.data.model.SubtitleTrack?) -> Unit,
    onSubtitlePositionChanged: (Float, Float) -> Unit,
    isFullscreen: Boolean,
    onBack: () -> Unit = {},
    isPausedByWifi: () -> Boolean = { false },
    onMobileResumePlayRequested: () -> Unit = {},
    isWifi: Boolean = true,
    keepScreenOn: Boolean = false,
    isPlaying: Boolean = false,
    hasAudioTracks: Boolean = false,
    danmakuSegments: Map<Int, List<DanmakuItem>> = emptyMap(),
    onDanmakuSegmentRequested: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val batteryLevel = remember {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
        bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    var currentTime by remember { mutableStateOf(timeFormat.format(System.currentTimeMillis())) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            currentTime = timeFormat.format(System.currentTimeMillis())
        }
    }
    val danmakuEnabled = AppSettings.danmakuEnabled
    val danmakuAvailable = DanmakuLayout.hasDanmakuAvailable(
        isOnline = uiState.videoInfo != null,
        onlineDanmakuCount = uiState.videoInfo?.stat?.danmaku ?: 0L,
        localSegmentCount = danmakuSegments.size
    )
    var activePanel by remember { mutableStateOf<PlayerPanelType?>(null) }
    val controlBar = remember {
        PlayerControlBar(
            onShowPanel = { activePanel = it },
            onDanmakuToggle = {
                val enabled = !AppSettings.danmakuEnabled
                AppSettings.danmakuEnabled = enabled
                if (enabled && !AppSettings.danmakuHintShown) {
                    android.widget.Toast.makeText(
                        context,
                        "弹幕已开启，长按「弹」可调整显示",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    AppSettings.danmakuHintShown = true
                } else {
                    android.widget.Toast.makeText(
                        context,
                        if (enabled) "弹幕已开启" else "弹幕已关闭",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }
    var showBackButton by remember { mutableStateOf(true) }
    var showSpeedToast by remember { mutableStateOf(false) }
    var showBrightnessOverlay by remember { mutableStateOf(false) }
    var showVolumeOverlay by remember { mutableStateOf(false) }
    var brightnessOverlayValue by remember { mutableStateOf(0.5f) }
    var volumeOverlayValue by remember { mutableStateOf(0.5f) }
    var overlayDismissKey by remember { mutableStateOf(0) }
    // 位置用 State 对象持有而不是 `by` 解包，避免整个 PlayerContent 以 10Hz 重组：
    // 只有真正读这个 State 的覆盖层才会被刷新。
    val observedPositionMs = remember { mutableLongStateOf(0L) }
    var seekPreviewVisible by remember { mutableStateOf(false) }
    var seekPreviewTargetMs by remember { mutableLongStateOf(0L) }
    var seekPreviewDurationMs by remember { mutableLongStateOf(0L) }
    var seekPreviewDeltaMs by remember { mutableLongStateOf(0L) }
    var seekPreviewDismissKey by remember { mutableIntStateOf(0) }
    var timeBarLeftPx by remember { mutableIntStateOf(0) }
    var timeBarWidthPx by remember { mutableIntStateOf(0) }
    var containerWidthPx by remember { mutableIntStateOf(0) }
    val previewWidthPx = with(LocalDensity.current) { 180.dp.roundToPx() }

    val showSeekPreview: (Long, Long, Long) -> Unit = { target, from, duration ->
        seekPreviewTargetMs = target
        seekPreviewDurationMs = duration
        seekPreviewDeltaMs = target - from
        seekPreviewVisible = true
    }

    LaunchedEffect(player, isPlaying) {
        // 播放时 10Hz 刷新字幕位置，暂停时低频轮询（seek 后也能刷新）。
        // 写入的是 State 对象，只有订阅它的覆盖层会被标记，不会重组整个播放页。
        if (isPlaying) {
            while (true) {
                observedPositionMs.longValue = player.currentPosition
                delay(100L)
            }
        } else {
            while (true) {
                observedPositionMs.longValue = player.currentPosition
                delay(500L)
            }
        }
    }

    LaunchedEffect(speedCtl.effectiveSpeed) {
        if (speedCtl.effectiveSpeed == 1.0f && !showSpeedToast) return@LaunchedEffect
        showSpeedToast = true
        delay(if (speedCtl.effectiveSpeed == 1.0f) 600 else 1500)
        showSpeedToast = false
    }

    LaunchedEffect(overlayDismissKey) {
        if (overlayDismissKey > 0) {
            delay(800)
            showBrightnessOverlay = false
            showVolumeOverlay = false
        }
    }

    LaunchedEffect(seekPreviewDismissKey) {
        if (seekPreviewDismissKey > 0) {
            delay(900)
            seekPreviewVisible = false
        }
    }

    // 进播放页只预热压缩字节，缩略图块在拖动时按需解码。
    LaunchedEffect(uiState.videoShot) {
        uiState.videoShot?.spriteUrls?.firstOrNull()?.let { ThumbnailLoader.prefetchSheet(it) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { containerWidthPx = it.size.width },
        contentAlignment = Alignment.Center
    ) {
        when {
            uiState.isLoading -> {
                CircularProgressIndicator()
            }
            uiState.error != null -> {
                LaunchedEffect(uiState.error) {
                    android.widget.Toast.makeText(context, uiState.error!!, android.widget.Toast.LENGTH_SHORT).show()
                    onBack()
                }
            }
            uiState.videoUrl != null -> {
                val exoPlayer = player
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).also { view ->
                            view.setBackgroundColor(android.graphics.Color.BLACK)
                            view.layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            view.player = exoPlayer
                            view.useController = true
                            view.setShowNextButton(false)
                            view.setShowPreviousButton(false)
                            view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            view.setFullscreenButtonClickListener {
                                onFullscreenToggle()
                            }

                            controlBar.attach(ctx, view, speedCtl)

                            val playPauseId = ctx.resources.getIdentifier("exo_play_pause", "id", ctx.packageName)
                            view.findViewById<View>(playPauseId)?.setOnClickListener {
                                if (AppSettings.wifiOnlyPlayback && isPausedByWifi() && !AppSettings.isWifiConnected(ctx)) {
                                    onMobileResumePlayRequested()
                                } else {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                            }

                            view.setControllerVisibilityListener(object : PlayerView.ControllerVisibilityListener {
                                override fun onVisibilityChanged(visibility: Int) {
                                    showBackButton = (visibility == View.VISIBLE)
                                }
                            })
                            showBackButton = view.isControllerFullyVisible()

                            // 进度条缩略图：记录进度条几何位置，并监听拖动。
                            val progressId = ctx.resources.getIdentifier("exo_progress", "id", ctx.packageName)
                            val timeBarView = view.findViewById<View>(progressId)
                            val updateBarGeometry = {
                                if (timeBarView != null) {
                                    val viewLoc = IntArray(2)
                                    val barLoc = IntArray(2)
                                    view.getLocationOnScreen(viewLoc)
                                    timeBarView.getLocationOnScreen(barLoc)
                                    timeBarLeftPx = barLoc[0] - viewLoc[0]
                                    timeBarWidthPx = timeBarView.width
                                }
                            }
                            view.post { updateBarGeometry() }
                            view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                                updateBarGeometry()
                            }
                            (timeBarView as? TimeBar)?.addListener(object : TimeBar.OnScrubListener {
                                override fun onScrubStart(timeBar: TimeBar, position: Long) {
                                    showSeekPreview(position, position, exoPlayer.duration.coerceAtLeast(0L))
                                }

                                override fun onScrubMove(timeBar: TimeBar, position: Long) {
                                    showSeekPreview(position, position, exoPlayer.duration.coerceAtLeast(0L))
                                }

                                override fun onScrubStop(timeBar: TimeBar, position: Long, canceled: Boolean) {
                                    seekPreviewDismissKey++
                                }
                            })

                            var touchStartX = 0f
                            var touchStartY = 0f
                            var isOnLeftEdge = false
                            var isOnRightEdge = false
                            var isVerticalSwipe = false
                            var isHorizontalSeek = false
                            var axisLocked = false
                            var seekStartPositionMs = 0L
                            val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop.toFloat()

                            val gestureDetector = GestureDetector(
                                ctx,
                                object : GestureDetector.SimpleOnGestureListener() {
                                    override fun onLongPress(e: MotionEvent) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        speedCtl.startOverride()
                                    }

                                    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                                        // 单击切换控制栏。用 onSingleTapConfirmed 而不是 onSingleTapUp，
                                        // 双击时不会回调，避免双击快进顺手把进度条闪一下。
                                        val visible = controllerVisibilityAfterTap(view.isControllerFullyVisible())
                                        if (visible) view.showController() else view.hideController()
                                        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "Gesture: singleTap controller -> $visible")
                                        return true
                                    }

                                    override fun onDoubleTap(e: MotionEvent): Boolean {
                                        val p = exoPlayer as? ExoPlayer ?: return true
                                        val from = p.currentPosition
                                        val zone = doubleTapZone(e.x, view.width)
                                        if (zone == DoubleTapZone.PAUSE) {
                                            if (p.isPlaying) {
                                                p.pause()
                                            } else {
                                                if (AppSettings.wifiOnlyPlayback && isPausedByWifi() && !AppSettings.isWifiConnected(ctx)) {
                                                    onMobileResumePlayRequested()
                                                } else {
                                                    p.play()
                                                }
                                            }
                                            return true
                                        }
                                        val target = doubleTapTargetMs(from, zone, p.duration)
                                        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "Gesture: doubleTap x=${e.x.toInt()}/${view.width} zone=$zone from=$from target=$target")
                                        if (target != from) {
                                            p.seekTo(target)
                                            showSeekPreview(target, from, p.duration.coerceAtLeast(0L))
                                            seekPreviewDismissKey++
                                        }
                                        return true
                                    }
                                }
                            )

                            val statusBarHeight = run {
                                val resourceId = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
                                if (resourceId > 0) ctx.resources.getDimensionPixelSize(resourceId) else 0
                            }

                            view.setOnTouchListener { _, event ->
                                gestureDetector.onTouchEvent(event)

                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN -> {
                                        if (event.y < statusBarHeight) {
                                            return@setOnTouchListener false
                                        }
                                        touchStartX = event.x
                                        touchStartY = event.y
                                        val w = view.width
                                        isOnLeftEdge = w > 0 && event.x < w * EDGE_ZONE_RATIO
                                        isOnRightEdge = w > 0 && event.x > w * (1f - EDGE_ZONE_RATIO)
                                        isVerticalSwipe = isOnLeftEdge || isOnRightEdge
                                        isHorizontalSeek = false
                                        axisLocked = false
                                        true
                                    }
                                    MotionEvent.ACTION_MOVE -> {
                                        if (speedCtl.isOverrideActive) return@setOnTouchListener true
                                        val dx = event.x - touchStartX
                                        val dy = event.y - touchStartY
                                        if (!axisLocked && (kotlin.math.abs(dx) > touchSlop || kotlin.math.abs(dy) > touchSlop)) {
                                            axisLocked = true
                                            if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                                                isHorizontalSeek = true
                                                seekStartPositionMs = exoPlayer.currentPosition
                                                showSeekPreview(
                                                    seekStartPositionMs,
                                                    seekStartPositionMs,
                                                    exoPlayer.duration.coerceAtLeast(0L)
                                                )
                                                if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "Gesture: horizontal seek start at ${seekStartPositionMs}ms")
                                                if (view.isControllerFullyVisible()) {
                                                    view.hideController()
                                                }
                                            }
                                        }
                                        if (isHorizontalSeek) {
                                            val target = clampSeekMs(
                                                seekStartPositionMs + seekDeltaMs(dx, view.width),
                                                exoPlayer.duration
                                            )
                                            showSeekPreview(
                                                target,
                                                seekStartPositionMs,
                                                exoPlayer.duration.coerceAtLeast(0L)
                                            )
                                            return@setOnTouchListener true
                                        }
                                        if (isVerticalSwipe && axisLocked) {
                                            val ady = kotlin.math.abs(dy)
                                            val adx = kotlin.math.abs(dx)
                                            if (ady > adx && ady > 5f) {
                                                if (isOnLeftEdge && !showBrightnessOverlay) {
                                                    showBrightnessOverlay = true
                                                    val activity = ctx as? Activity
                                                    if (activity != null) {
                                                        val b = activity.window.attributes.screenBrightness
                                                        brightnessOverlayValue = if (b < 0f) 0.5f else b
                                                    }
                                                }
                                                if (isOnRightEdge && !showVolumeOverlay) {
                                                    showVolumeOverlay = true
                                                    val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                                    if (audioManager != null) {
                                                        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                                        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                                        volumeOverlayValue = if (max > 0) cur.toFloat() / max else 0f
                                                    }
                                                }
                                                val delta = (touchStartY - event.y) / view.height
                                                if (isOnLeftEdge) {
                                                    val activity = ctx as? Activity
                                                    if (activity != null) {
                                                        val lp = activity.window.attributes
                                                        val current = lp.screenBrightness
                                                        val newB = if (current < 0f) 0.5f + delta else current + delta
                                                        lp.screenBrightness = newB.coerceIn(0.01f, 1.0f)
                                                        activity.window.attributes = lp
                                                        brightnessOverlayValue = newB.coerceIn(0.01f, 1.0f)
                                                    }
                                                } else {
                                                    val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                                    if (audioManager != null) {
                                                        val maxV = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                                        val curV = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                                        val newV = (curV + (delta * maxV).toInt()).coerceIn(0, maxV)
                                                        if (newV != curV) {
                                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newV, 0)
                                                        }
                                                        volumeOverlayValue = newV.toFloat() / maxV
                                                    }
                                                }
                                                touchStartY = event.y
                                                return@setOnTouchListener true
                                            }
                                        }
                                        true
                                    }
                                    MotionEvent.ACTION_UP -> {
                                        if (speedCtl.isOverrideActive) {
                                            speedCtl.stopOverride()
                                            showSpeedToast = true
                                        }
                                        if (isHorizontalSeek) {
                                            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "Gesture: seek commit to ${seekPreviewTargetMs}ms")
                                            exoPlayer.seekTo(seekPreviewTargetMs)
                                            isHorizontalSeek = false
                                            seekPreviewDismissKey++
                                        }
                                        if (showBrightnessOverlay || showVolumeOverlay) {
                                            overlayDismissKey++
                                        }
                                        isVerticalSwipe = false
                                        axisLocked = false
                                        true
                                    }
                                    MotionEvent.ACTION_CANCEL -> {
                                        if (speedCtl.isOverrideActive) speedCtl.stopOverride()
                                        if (isHorizontalSeek) {
                                            isHorizontalSeek = false
                                            seekPreviewVisible = false
                                        }
                                        isVerticalSwipe = false
                                        axisLocked = false
                                        true
                                    }
                                    else -> false
                                }
                            }
                        }
                    },
                    update = {
                        it.keepScreenOn = keepScreenOn
                        controlBar.update(
                            speedCtl.baseSpeed,
                            uiState.currentQuality,
                            uiState.availableQualities,
                            uiState.availableSubtitles,
                            uiState.currentSubtitle,
                            uiState.subtitleEnabled,
                            danmakuEnabled,
                            danmakuAvailable,
                            hasAudioTracks
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (DanmakuLayout.hasPlayableMedia(uiState.videoUrl)) {
            val videoAspect = uiState.dashVideo
                ?.takeIf { it.height > 0 }
                ?.let { it.width.toFloat() / it.height }
                ?: 0f
            DanmakuOverlay(
                player = player,
                segments = danmakuSegments,
                isPlaying = isPlaying,
                videoAspectRatio = videoAspect,
                pageCid = uiState.currentPage?.cid ?: 0L,
                onRequestSegment = onDanmakuSegmentRequested,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isFullscreen && showBackButton) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(36.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回视频详情",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = currentTime,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.Center)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp)
                ) {
                    Icon(
                        imageVector = if (isWifi) Icons.Filled.Wifi else Icons.Filled.SignalCellularAlt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isWifi) "WiFi" else "流量",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "·",
                        color = Color.White.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Filled.BatteryStd,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "$batteryLevel%",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        if (showSpeedToast) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "%.1fx".format(speedCtl.effectiveSpeed),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        if (seekPreviewVisible) {
            val shot = uiState.videoShot
            val frameSec = (seekPreviewTargetMs / 1000L).toInt()
            val frameIndex = shot?.let { frameIndexFor(it.frameTimesSec, frameSec) } ?: 0
            val sheetUrl = shot?.let { it.spriteUrls.getOrNull(frameIndex / it.perSheet) }
            // 只解码当前预览帧对应的那一块缩略图，并随目标帧异步切换。
            val tileBitmap by produceState<ImageBitmap?>(
                initialValue = null,
                shot,
                sheetUrl,
                frameIndex
            ) {
                val currentShot = shot
                val url = sheetUrl
                if (currentShot != null && url != null) {
                    // 拖动时目标帧每帧都在变，等手指停下（或慢速拖）再解码，
                    // 避免为中间帧做几十次无用解码。
                    delay(THUMBNAIL_DEBOUNCE_MS)
                    value = ThumbnailLoader.loadTile(
                        url = url,
                        frameIndex = frameIndex,
                        cols = currentShot.cols,
                        rows = currentShot.rows,
                        tileWidth = currentShot.tileWidth,
                        tileHeight = currentShot.tileHeight
                    )?.asImageBitmap()
                }
            }
            val centerX = previewCenterXPx(
                targetMs = seekPreviewTargetMs,
                durationMs = seekPreviewDurationMs,
                barLeftPx = timeBarLeftPx,
                barWidthPx = timeBarWidthPx,
                previewWidthPx = previewWidthPx,
                containerWidthPx = containerWidthPx
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 88.dp)
                    .offset { IntOffset(centerX - containerWidthPx / 2, 0) }
                    .width(180.dp)
                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                    .padding(4.dp)
            ) {
                tileBitmap?.let { bitmap ->
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
                            .clip(RoundedCornerShape(4.dp))
                    ) {
                        drawImage(
                            image = bitmap,
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                            filterQuality = FilterQuality.Medium
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = "${formatSeekTime(seekPreviewTargetMs)} / ${formatSeekTime(seekPreviewDurationMs)}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium
                )
                if (seekPreviewDeltaMs != 0L) {
                    Text(
                        text = if (seekPreviewDeltaMs > 0) {
                            "+${seekPreviewDeltaMs / 1000}s"
                        } else {
                            "-${-seekPreviewDeltaMs / 1000}s"
                        },
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        SubtitleOverlay(
            cues = uiState.subtitleCues,
            positionMs = observedPositionMs,
            offsetX = uiState.subtitleOffsetX,
            offsetY = uiState.subtitleOffsetY,
            onPositionChanged = onSubtitlePositionChanged,
            modifier = Modifier.fillMaxSize()
        )

        activePanel?.let { type ->
            PlayerPopupHost(
                type = type,
                uiState = uiState,
                player = player,
                speedCtl = speedCtl,
                onDismiss = { activePanel = null },
                onQualitySelected = onQualitySelected,
                onSubtitleSelected = onSubtitleSelected,
                onSpeedSelected = { speed ->
                    speedCtl.setBase(speed)
                    controlBar.setSpeedLabel(speed)
                }
            )
        }

        AnimatedVisibility(
            visible = showBrightnessOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Box(
                modifier = Modifier
                    .padding(start = 48.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.BrightnessHigh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${(brightnessOverlayValue * 100).toInt()}%",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(100.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.3f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(brightnessOverlayValue)
                                .align(Alignment.BottomCenter)
                                .background(Color.White, RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showVolumeOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Box(
                modifier = Modifier
                    .padding(end = 48.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${(volumeOverlayValue * 100).toInt()}%",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(100.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.3f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(volumeOverlayValue)
                                .align(Alignment.BottomCenter)
                                .background(Color.White, RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }
    }
}

/** 进度条预览缩略图的解码防抖窗口。 */
private const val THUMBNAIL_DEBOUNCE_MS = 100L
