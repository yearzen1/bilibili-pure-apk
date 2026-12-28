package com.bilibili.pure.data.repository

import android.util.Log
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.BuildConfig
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.danmaku.DanmakuProtoParser
import com.bilibili.pure.domain.requestResult
import com.bilibili.pure.data.model.toDomain
import com.bilibili.pure.domain.model.*
import com.bilibili.pure.domain.port.PlaybackPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PlaybackRepository(
    private val api: BilibiliApi,
    private val client: okhttp3.Call.Factory
) : PlaybackPort {
    override suspend fun getVideoInfo(bvid: String): Result<VideoInfo> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getVideoInfo: bvid=$bvid")
        return requestResult {
            val response = api.getVideoInfo(bvid)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getVideoInfo response: code=${response.code} msg=${response.message}")
            if (response.code == 0) {
                response.data?.toDomain() ?: throw Exception("Video not found")
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getVideoInfo failed", it) }
    }

    override suspend fun getPlayUrl(bvid: String, cid: Long, qn: Int): Result<String> = requestResult {
        val response = api.getPlayUrl(bvid = bvid, cid = cid, qn = qn)
        check(response.code == 0) { response.message }
        response.data?.durl?.firstOrNull()?.url?.takeIf { it.isNotBlank() }
            ?: error("No playable URL")
    }

    override suspend fun getPlayUrlDash(bvid: String, cid: Long): Result<PlayUrlInfo> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getPlayUrlDash: bvid=$bvid cid=$cid fnval=16")
        return requestResult {
            val response = api.getPlayUrlDash(bvid = bvid, cid = cid)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getPlayUrlDash response: code=${response.code} msg=${response.message}")
            if (response.code == 0) {
                val playUrl = response.data?.toDomain() ?: throw Exception("No play URL data")
                if (BuildConfig.DEBUG) {
                    val acceptDesc = playUrl.accept_description?.joinToString(", ") ?: "N/A"
                    val acceptQual = playUrl.accept_quality?.joinToString(", ") ?: "N/A"
                    val videoCount = playUrl.dash?.video?.size ?: 0
                    val audioCount = playUrl.dash?.audio?.size ?: 0
                    Log.d(BilibiliApp.TAG, "getPlayUrlDash success: accept=[$acceptQual]($acceptDesc) video=$videoCount audio=$audioCount")
                    playUrl.dash?.video?.forEach { v ->
                        Log.d(BilibiliApp.TAG, "  video: id=${v.id} ${v.width}x${v.height} codec=${v.codecs} bw=${v.bandwidth}")
                    }
                    playUrl.dash?.audio?.forEach { a ->
                        Log.d(BilibiliApp.TAG, "  audio: id=${a.id} codec=${a.codecs} bw=${a.bandwidth}")
                    }
                }
                playUrl
            } else {
                Log.w(BilibiliApp.TAG, "getPlayUrlDash failed: code=${response.code} msg=${response.message}")
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getPlayUrlDash exception", it) }
    }

    override suspend fun getSubtitleTracks(aid: Long, cid: Long): Result<List<SubtitleTrack>> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSubtitleTracks: aid=$aid cid=$cid")
        return requestResult {
            val response = api.getPlayerInfo(aid = aid, cid = cid)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSubtitleTracks response: code=${response.code}")
            if (response.code == 0) {
                val subtitles = response.data?.subtitle?.subtitles ?: emptyList()
                subtitles.map { track ->
                    SubtitleTrack(
                        id = track.id,
                        lan = track.lan,
                        lanDoc = track.lan_doc,
                        subtitleUrl = track.subtitleUrl.let { url ->
                            if (url.startsWith("//")) "https:$url" else url
                        },
                        type = track.type,
                        aiStatus = track.aiStatus
                    )
                }.filter { it.subtitleUrl.isNotBlank() }
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getSubtitleTracks failed", it) }
    }

    /** 拉取进度条缩略图雪碧图信息；失败或数据不完整时返回失败，由调用方静默降级。 */
    override suspend fun getVideoShot(aid: Long, cid: Long): Result<VideoShot> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getVideoShot: aid=$aid cid=$cid")
        return requestResult {
            val response = api.getVideoShot(aid = aid, cid = cid)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getVideoShot response: code=${response.code}")
            if (response.code != 0) throw Exception(response.message)
            val raw = response.data ?: throw Exception("empty data")
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getVideoShot raw: grid=${raw.imgXLen}x${raw.imgYLen} tile=${raw.imgXSize}x${raw.imgYSize} sheets=${raw.image.size} frames=${raw.index.size}")
            val shot = VideoShot(
                spriteUrls = raw.image.map { url -> if (url.startsWith("//")) "https:$url" else url },
                cols = raw.imgXLen,
                rows = raw.imgYLen,
                tileWidth = raw.imgXSize,
                tileHeight = raw.imgYSize,
                frameTimesSec = raw.index
            )
            if (!shot.isValid) throw Exception("invalid videoshot data")
            shot
        }.onFailure { Log.w(BilibiliApp.TAG, "getVideoShot failed: ${it.message}") }
    }

    /** 拉取一段弹幕；失败或数据为空时返回空列表，由调用方静默降级。 */
    override suspend fun getDanmakuSegment(aid: Long, cid: Long, segmentIndex: Int): Result<List<DanmakuItem>> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getDanmakuSegment: aid=$aid cid=$cid index=$segmentIndex")
        return requestResult {
            val response = api.getDanmakuSegment(cid = cid, aid = aid, segmentIndex = segmentIndex)
            // B 站对没有弹幕的分段返回 304，这里按空段处理。
            if (response.code() == 304) return@requestResult emptyList()
            if (!response.isSuccessful) throw Exception("HTTP ${response.code()}")
            // 读 body 与 protobuf 解析都可能耗时数百毫秒，不能留在主线程。
            val bytes = withContext(Dispatchers.IO) {
                response.body()?.use { it.bytes() } ?: ByteArray(0)
            }
            val items = withContext(Dispatchers.Default) {
                DanmakuProtoParser.parse(bytes).also {
                    if (BuildConfig.DEBUG) {
                        Log.d(BilibiliApp.TAG, "getDanmakuSegment: parsed on ${Thread.currentThread().name}")
                    }
                }
            }
            if (BuildConfig.DEBUG) Log.d(
                BilibiliApp.TAG,
                "getDanmakuSegment: aid=$aid cid=$cid index=$segmentIndex bytes=${bytes.size} items=${items.size}"
            )
            items
        }.onFailure {
            Log.w(
                BilibiliApp.TAG,
                "getDanmakuSegment failed: aid=$aid cid=$cid index=$segmentIndex",
                it
            )
        }
    }

    override suspend fun getSubtitleContent(url: String): Result<SubtitleBody> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSubtitleContent: url=${url.take(80)}")
        return requestResult {
            val request = okhttp3.Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                .header("Referer", "https://www.bilibili.com/")
                .build()
            val responseBody = withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    response.body?.string() ?: throw Exception("Empty response")
                }
            }
            val body = com.google.gson.Gson().fromJson(responseBody, com.bilibili.pure.data.model.SubtitleBody::class.java).toDomain()
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSubtitleContent: ${body.body.size} cues")
            body
        }.onFailure { Log.e(BilibiliApp.TAG, "getSubtitleContent failed", it) }
    }
}
