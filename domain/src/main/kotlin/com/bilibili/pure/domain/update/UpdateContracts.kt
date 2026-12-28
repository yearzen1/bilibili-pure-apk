package com.bilibili.pure.domain.update

import java.io.File

data class UpdateInfo(
    val tagName: String,
    val apkUrl: String,
    val apkSize: Long,
    val releaseNotes: String
)

interface UpdateSource {
    suspend fun checkLatest(): Result<UpdateInfo>

    fun isNewerVersion(latestTag: String): Boolean
}

interface UpdateDownloaderApi {
    fun findExisting(tag: String, expectedSize: Long): File?

    suspend fun download(
        url: String,
        tag: String,
        progress: (downloaded: Long, total: Long) -> Unit,
        isPaused: () -> Boolean
    ): Result<File>

    fun install(apkFile: File): Boolean

    fun hasInstallPermission(): Boolean

    fun openInstallPermissionSettings()
}
