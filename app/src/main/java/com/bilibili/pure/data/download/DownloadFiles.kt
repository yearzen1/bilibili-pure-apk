package com.bilibili.pure.data.download

import com.bilibili.pure.data.model.DownloadInfo
import java.io.File
import java.util.UUID

internal val DownloadInfo.isActiveTask: Boolean
    get() = status == DownloadInfo.STATUS_PENDING || status == DownloadInfo.STATUS_DOWNLOADING

/** 名称仅用于展示。每次新建都分配独立路径，续传则使用已经保存的路径。 */
internal fun newVideoFile(directory: File): File =
    File(directory, "${UUID.randomUUID()}.mp4")

/**
 * 首次读取旧版本记录。进程重启后没有对应的 Job，等待用户主动恢复。
 * 旧版同名任务可能指向相同视频，无法判定归属的断点需单独重下。
 * 已完成文件保留原路径，最后一个引用删除时再清理。
 */
internal fun recoverDownloads(records: List<DownloadInfo>, directory: File): List<DownloadInfo> {
    val owners = records.groupingBy { it.filePath.lowercase() }.eachCount()
    return records.map { record ->
        when {
            record.status == DownloadInfo.STATUS_COMPLETED -> record
            owners.getValue(record.filePath.lowercase()) > 1 -> record.copy(
                status = DownloadInfo.STATUS_PAUSED, fileSize = 0, speed = 0, totalSize = -1,
                filePath = newVideoFile(directory).absolutePath
            )
            record.isActiveTask -> record.copy(
                status = DownloadInfo.STATUS_PAUSED, fileSize = File(record.filePath).length(), speed = 0
            )
            else -> record
        }
    }
}
