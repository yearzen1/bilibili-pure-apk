package com.bilibili.pure.domain.download

import com.bilibili.pure.domain.model.DownloadInfo

val DownloadInfo.isActiveTask: Boolean
    get() = status == DownloadInfo.STATUS_PENDING || status == DownloadInfo.STATUS_DOWNLOADING

val DownloadInfo.canResume: Boolean
    get() = status == DownloadInfo.STATUS_PAUSED || status == DownloadInfo.STATUS_FAILED

/** 同一分 P 只保留一个任务。恢复时沿用原断点，换画质需要先删除旧任务。 */
fun requestPending(existing: DownloadInfo?, request: DownloadInfo): DownloadInfo? {
    if (existing != null && (!existing.canResume || existing.quality != request.quality)) return null
    return (existing ?: request).copy(status = DownloadInfo.STATUS_PENDING, speed = 0)
}

/** 队列启动、暂停、失败和完成时的速度及已写入长度采用同一套规则。 */
fun DownloadInfo.paused(bytes: Long) =
    copy(status = DownloadInfo.STATUS_PAUSED, fileSize = bytes, speed = 0)

fun DownloadInfo.failed(bytes: Long = fileSize) =
    copy(status = DownloadInfo.STATUS_FAILED, fileSize = bytes, speed = 0)

fun DownloadInfo.completed(bytes: Long) =
    copy(status = DownloadInfo.STATUS_COMPLETED, fileSize = bytes, speed = 0)
