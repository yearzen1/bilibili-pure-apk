package com.bilibili.pure.domain.player

import com.bilibili.pure.domain.model.DanmakuItem
import com.bilibili.pure.domain.model.SubtitleCue
import com.bilibili.pure.domain.model.SubtitleTrack

data class LocalEpisode(
    val url: String,
    val tracks: List<SubtitleTrack>,
    val cues: Map<String, List<SubtitleCue>>,
    val danmaku: Map<Int, List<DanmakuItem>>
)

interface LocalPlaybackPort {
    suspend fun playlist(bvid: String, cid: Long?): PlaybackPlaylist?
    suspend fun open(path: String): LocalEpisode?
}

data class SubtitleSettings(
    val lan: String,
    val enabled: Boolean,
    val offsetX: Float,
    val offsetY: Float
)

interface PlaybackPreferencesPort {
    fun flush()
    fun lastCid(aid: Long): Long?
    fun resumeMs(aid: Long, cid: Long): Long
    fun report(aid: Long, cid: Long, seconds: Long, duration: Long)
    fun subtitles(aid: Long, cid: Long): SubtitleSettings?
    fun saveSubtitles(aid: Long, cid: Long, settings: SubtitleSettings)
}
