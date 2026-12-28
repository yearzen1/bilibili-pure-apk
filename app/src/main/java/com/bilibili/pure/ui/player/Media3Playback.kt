package com.bilibili.pure.ui.player

import android.content.Context
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.bilibili.pure.domain.player.BoundEpisode
import kotlinx.coroutines.delay
import okhttp3.Call

/** 播放器与播放页面同生命周期。全屏切换复用实例，离开页面时释放。 */
@Composable
internal fun rememberMedia3Playback(
    vm: PlayerViewModel,
    mediaClient: Call.Factory,
    state: PlayerUiState,
    access: PlaybackAccess
): Media3Playback {
    val context = LocalContext.current
    val media = remember(context, mediaClient, vm, access) { Media3Playback(context, mediaClient, vm, access) }
    DisposableEffect(media) {
        onDispose { media.release() }
    }
    LaunchedEffect(media, state.episode, state.videoUrl, state.dashAudio, access.blocked) {
        access.refresh()
        media.bind(state, access.blocked)
    }
    LaunchedEffect(media, media.playing, media.boundEpisode) {
        if (media.playing) {
            while (true) {
                delay(30_000)
                media.reportBoundPosition()
            }
        } else if (!media.player.playWhenReady) {
            media.reportBoundPosition()
        }
    }
    return media
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class Media3Playback(
    context: Context,
    mediaClient: Call.Factory,
    private val vm: PlayerViewModel,
    private val access: PlaybackAccess
) : Player.Listener {
    private val sources = ProgressiveMediaSource.Factory(
        DefaultDataSource.Factory(context, OkHttpDataSource.Factory(mediaClient))
    )
    val player = ExoPlayer.Builder(context).build().apply {
        playWhenReady = true
        repeatMode = Player.REPEAT_MODE_OFF
        addListener(this@Media3Playback)
    }
    val speed = SpeedController(player)
    var playing by mutableStateOf(false)
        private set
    var hasAudioTracks by mutableStateOf(false)
        private set
    var playWhenReady by mutableStateOf(true)
        private set
    var playbackState by mutableIntStateOf(Player.STATE_IDLE)
        private set
    private var boundUrl: String? = null
    var boundEpisode by mutableStateOf<BoundEpisode?>(null)
        private set

    fun bind(state: PlayerUiState, networkBlocked: Boolean) {
        val episode = state.episode
        if (state.videoUrl == null || episode == null) {
            boundEpisode = null
            boundUrl = null
            player.stop()
            player.clearMediaItems()
            return
        }
        if (networkBlocked) {
            // 手动暂停后切换网络也要停止预缓冲。恢复后仅重建当前分 P。
            player.stop()
            return
        }
        val startAt = episode.startPositionMs(boundEpisode, player.currentPosition, state.resumePositionMs)
        player.setMediaSource(mediaSource(state.videoUrl, state.dashAudio?.getUrl()), startAt)
        boundEpisode = episode
        boundUrl = state.videoUrl
        player.prepare()
    }

    private fun mediaSource(video: String, audio: String?): MediaSource {
        val videoSource = sources.createMediaSource(MediaItem.fromUri(video))
        if (audio == null) return videoSource
        return MergingMediaSource(videoSource, sources.createMediaSource(MediaItem.fromUri(audio)))
    }

    fun reportBoundPosition() {
        vm.reportProgress(boundEpisode, player.currentPosition, player.duration)
    }

    override fun onPlaybackStateChanged(state: Int) {
        playbackState = state
        if (state != Player.STATE_ENDED) return
        val bound = boundEpisode ?: return
        val current = vm.uiState.value
        if (current.isLoading || current.episode != bound || current.videoUrl != boundUrl) return
        reportBoundPosition()
        val index = current.pages.indexOfFirst { it.cid == bound.cid }
        if (index >= 0) current.pages.getOrNull(index + 1)?.let { next ->
            access.request { vm.selectPage(next) }
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        Log.e("BiliPure", "Player: ${error.errorCodeName}")
        val current = vm.uiState.value
        if (boundEpisode != null && boundEpisode == current.episode && current.videoUrl == boundUrl) {
            reportBoundPosition()
            vm.playbackFailed()
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        playing = isPlaying
    }

    override fun onTracksChanged(tracks: Tracks) {
        hasAudioTracks = tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        this.playWhenReady = playWhenReady
        if (playWhenReady) {
            // Media3 的硬件播放键等入口也需校验，不能仅依赖自定义按钮。
            access.refresh()
            if (access.blocked) {
                player.pause()
                access.request { player.play() }
            }
        }
    }

    fun release() {
        reportBoundPosition()
        player.removeListener(this)
        player.release()
    }
}
