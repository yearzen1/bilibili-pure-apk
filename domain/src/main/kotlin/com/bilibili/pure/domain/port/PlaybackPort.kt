package com.bilibili.pure.domain.port

import com.bilibili.pure.domain.model.*

interface PlaybackPort {
    suspend fun getVideoInfo(bvid: String): Result<VideoInfo>
    suspend fun getPlayUrl(bvid: String, cid: Long, qn: Int): Result<String>
    suspend fun getPlayUrlDash(bvid: String, cid: Long): Result<PlayUrlInfo>
    suspend fun getSubtitleTracks(aid: Long, cid: Long): Result<List<SubtitleTrack>>
    suspend fun getVideoShot(aid: Long, cid: Long): Result<VideoShot>
    suspend fun getDanmakuSegment(aid: Long, cid: Long, segmentIndex: Int): Result<List<DanmakuItem>>
    suspend fun getSubtitleContent(url: String): Result<SubtitleBody>
}
