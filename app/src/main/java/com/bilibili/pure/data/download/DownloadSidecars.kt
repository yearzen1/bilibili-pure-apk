package com.bilibili.pure.data.download

import android.util.Log
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.data.danmaku.DanmakuFileCodec
import com.bilibili.pure.domain.model.DanmakuItem
import com.bilibili.pure.domain.model.DownloadInfo
import com.bilibili.pure.domain.port.PlaybackPort
import com.google.gson.Gson
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class DownloadSidecars(private val repository: PlaybackPort) {
    private companion object {
        const val TAG = BilibiliApp.TAG
        /** 单视频最多下载 100 段（约 10 小时），避免异常时长导致请求失控。 */
        const val MAX_DANMAKU_SEGMENTS = 100
    }

    suspend fun download(info: DownloadInfo, file: File) {
        downloadSubtitles(info, file)
        downloadDanmaku(info, file)
    }

    private suspend fun downloadSubtitles(info: DownloadInfo, videoFile: File) {
        if (info.aid == 0L) {
            Log.d(TAG, "Subtitle skip: aid=0 for ${info.id}")
            return
        }
        try {
            val tracks = repository.getSubtitleTracks(info.aid, info.cid).getOrNull()
            if (tracks.isNullOrEmpty()) {
                Log.d(TAG, "Subtitle skip: no tracks for ${info.id}")
                return
            }
            val baseName = videoFile.nameWithoutExtension
            val dir = videoFile.parentFile ?: return
            for (track in tracks) {
                currentCoroutineContext().ensureActive()
                try {
                    val body = repository.getSubtitleContent(track.subtitleUrl).getOrNull() ?: continue
                    val subFile = File(dir, "${baseName}_${track.lan}.json")
                    withContext(Dispatchers.IO) {
                        subFile.writeText(Gson().toJson(body))
                    }
                    Log.d(TAG, "Subtitle saved: ${subFile.name} (${body.body.size} cues)")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Subtitle download failed for ${track.lan}: ${e.message}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Subtitle tracks fetch failed: ${e.message}")
        }
    }

    /**
     * 下载视频对应的完整弹幕并保存为 sidecar 文件。
     *
     * 弹幕属于附属内容：任何失败都只记日志，不改变视频下载状态。
     */
    private suspend fun downloadDanmaku(info: DownloadInfo, videoFile: File) {
        if (info.aid == 0L) {
            Log.d(TAG, "Danmaku skip: aid=0 for ${info.id}")
            return
        }
        val durationSec = if (info.durationSec > 0L) {
            info.durationSec
        } else {
            resolveDurationSec(info)
        }
        if (durationSec <= 0L) {
            Log.d(TAG, "Danmaku skip: duration unknown for ${info.id}")
            return
        }

        val totalSegments = DanmakuFileCodec.segmentCount(durationSec)
            .coerceAtMost(MAX_DANMAKU_SEGMENTS)
        if (totalSegments <= 0) return

        val segments = LinkedHashMap<Int, List<DanmakuItem>>()
        var itemCount = 0
        for (index in 1..totalSegments) {
            currentCoroutineContext().ensureActive()
            val items = repository.getDanmakuSegment(info.aid, info.cid, index).getOrNull()
            if (items == null) {
                Log.w(TAG, "Danmaku segment failed: ${info.id} index=$index")
                continue
            }
            segments[index] = items
            itemCount += items.size
        }

        if (segments.isEmpty()) {
            Log.w(TAG, "Danmaku skip: no segments fetched for ${info.id}")
            return
        }

        currentCoroutineContext().ensureActive()
        try {
            DanmakuFileCodec.writeTo(videoFile, segments)
            Log.d(
                TAG,
                "Danmaku saved: ${DanmakuFileCodec.sidecarName(videoFile.name)} " +
                    "segments=${segments.size} items=$itemCount"
            )
        } catch (e: Exception) {
            Log.w(TAG, "Danmaku save failed: ${info.id}", e)
        }
    }

    /** 旧记录没有 durationSec 时，用视频信息接口兜底解析当前分 P 时长。 */
    private suspend fun resolveDurationSec(info: DownloadInfo): Long {
        return try {
            repository.getVideoInfo(info.bvid).getOrNull()
                ?.pages?.find { it.cid == info.cid }?.duration ?: 0L
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Danmaku duration resolve failed: ${info.id}", e)
            0L
        }
    }

    fun delete(videoFilePath: String) {
        val file = File(videoFilePath)
        val dir = file.parentFile ?: return
        val baseName = file.nameWithoutExtension
        dir.listFiles()?.filter {
            it.name.startsWith("${baseName}_") && it.name.endsWith(".json")
        }?.forEach { it.delete() }
        DanmakuFileCodec.sidecarFile(file).delete()
    }
}
