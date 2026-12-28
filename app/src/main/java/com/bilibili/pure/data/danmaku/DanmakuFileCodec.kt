package com.bilibili.pure.data.danmaku

import com.bilibili.pure.domain.model.DanmakuItem
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/**
 * 下载视频的弹幕 sidecar 文件编解码。
 *
 * 文件与视频同目录，命名为 `{视频文件名}.danmaku.json`，内容为
 * `Map<分段序号, 弹幕列表>`。本地播放时直接还原为弹幕层需要的分段结构。
 */
object DanmakuFileCodec {

    const val SIDECAR_SUFFIX = ".danmaku.json"

    private const val SEGMENT_SECONDS = 360L
    private val gson = Gson()
    private val type = object : TypeToken<Map<Int, List<DanmakuItem>>>() {}.type

    /** 按 6 分钟一段计算下载需要的分段数；时长未知时返回 0。 */
    fun segmentCount(durationSec: Long): Int {
        if (durationSec <= 0L) return 0
        return ((durationSec + SEGMENT_SECONDS - 1) / SEGMENT_SECONDS).toInt()
    }

    /** 由视频文件名推导弹幕文件名，例如 `video.mp4` -> `video.danmaku.json`。 */
    fun sidecarName(videoFileName: String): String {
        val baseName = videoFileName.substringBeforeLast('.', videoFileName)
        return baseName + SIDECAR_SUFFIX
    }

    /** 与视频文件同目录的弹幕文件。 */
    fun sidecarFile(videoFile: File): File =
        File(videoFile.parentFile, sidecarName(videoFile.name))

    /** 字幕以视频名和下划线开头，排除弹幕文件。 */
    fun isSubtitleSidecar(fileName: String, videoFileName: String): Boolean {
        val baseName = videoFileName.substringBeforeLast('.', videoFileName)
        return fileName.startsWith("${baseName}_") &&
            fileName.endsWith(".json") &&
            fileName != "${baseName}_.json" &&
            !fileName.endsWith(SIDECAR_SUFFIX)
    }

    /** 旧文件名可能互为前缀。按同目录最长视频名匹配，保留语言代码中的下划线。 */
    internal fun subtitleFiles(video: File, knownPaths: List<String>): List<File> {
        val dir = video.parentFile ?: return emptyList()
        val files = dir.listFiles() ?: return emptyList()
        val prefix = "${video.nameWithoutExtension}_"
        // 下载记录也参与匹配，保护视频暂时不存在的其他任务。
        val registered = knownPaths.asSequence().map { File(it) }.filter { it.parentFile == dir }
        val present = files.asSequence().filter { it.extension.equals("mp4", ignoreCase = true) }
        val longerPrefixes = (registered + present)
            .map { it.nameWithoutExtension }
            .filter { it.startsWith(prefix) }
            .map { "${it}_" }
            .toSet()
        return files.filter { file ->
            isSubtitleSidecar(file.name, video.name) &&
                longerPrefixes.none { file.name.startsWith(it) } && file.isFile
        }
    }

    fun encode(segments: Map<Int, List<DanmakuItem>>): String = gson.toJson(segments)

    fun decode(json: String?): Map<Int, List<DanmakuItem>> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            gson.fromJson<Map<Int, List<DanmakuItem>>>(json, type) ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /** 原子写入弹幕 sidecar：先写临时文件，再替换目标文件。 */
    fun writeTo(videoFile: File, segments: Map<Int, List<DanmakuItem>>) {
        val target = sidecarFile(videoFile)
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(encode(segments))
        if (target.exists() && !target.delete()) {
            target.writeText(tmp.readText())
            tmp.delete()
            return
        }
        if (!tmp.renameTo(target)) {
            target.writeText(tmp.readText())
            tmp.delete()
        }
    }

    /** 读取视频对应的弹幕 sidecar；文件不存在或损坏时返回空 Map。 */
    fun readFrom(videoFile: File): Map<Int, List<DanmakuItem>> {
        val file = sidecarFile(videoFile)
        if (!file.isFile) return emptyMap()
        return decode(runCatching { file.readText() }.getOrNull())
    }
}
