package com.bilibili.pure.data.player

import com.bilibili.pure.data.danmaku.DanmakuFileCodec
import com.bilibili.pure.domain.model.DownloadInfo
import com.bilibili.pure.domain.model.SubtitleBody
import com.bilibili.pure.domain.model.SubtitleCue
import com.bilibili.pure.domain.model.SubtitleTrack
import com.bilibili.pure.domain.player.LocalEpisode
import com.bilibili.pure.domain.player.LocalPlaybackPort
import com.bilibili.pure.domain.player.localPlaylist
import com.google.gson.Gson
import com.google.gson.JsonParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** 附属文件只解析一次，切换字幕时复用同一集已经读取的内容。 */
class LocalPlaybackAdapter(
    private val downloads: () -> List<DownloadInfo>
) : LocalPlaybackPort {
    private val gson = Gson()

    override suspend fun playlist(bvid: String, cid: Long?) = withContext(Dispatchers.IO) {
        localPlaylist(downloads(), bvid, cid)
    }

    override suspend fun open(path: String): LocalEpisode? = withContext(Dispatchers.IO) {
        val video = File(path)
        if (!video.isFile || !video.canRead()) return@withContext null
        val prefix = "${video.nameWithoutExtension}_"
        val tracks = mutableListOf<SubtitleTrack>()
        val cues = mutableMapOf<String, List<SubtitleCue>>()
        for (file in video.parentFile?.listFiles().orEmpty()) {
            if (!file.name.startsWith(prefix) || !DanmakuFileCodec.isSubtitleSidecar(file.name, video.name)) continue
            val language = file.name.removePrefix(prefix).removeSuffix(".json")
            val parsed = readSubtitle(file) ?: continue
            cues[language] = parsed
            tracks.add(SubtitleTrack(
                id = language.hashCode().toLong(), lan = language, lanDoc = language,
                subtitleUrl = file.absolutePath, type = 0
            ))
        }
        LocalEpisode("file://${video.absolutePath}", tracks, cues, DanmakuFileCodec.readFrom(video))
    }

    // 可选字幕损坏不应阻止离线播放。
    private fun readSubtitle(file: File): List<SubtitleCue>? = try {
        file.bufferedReader().use { gson.fromJson(it, SubtitleBody::class.java)?.body }
    } catch (_: IOException) {
        null
    } catch (_: JsonParseException) {
        null
    }
}
