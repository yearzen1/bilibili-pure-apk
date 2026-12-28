package com.bilibili.pure.domain.model

data class PlayUrlInfo(
    val quality: Int,
    val format: String,
    val timelength: Long,
    val accept_quality: List<Int>? = null,
    val accept_description: List<String>? = null,
    val durl: List<DurlItem>? = null,
    val dash: DashData? = null
)

data class DurlItem(
    val url: String,
    val length: Long,
    val size: Long
)

data class DashData(
    val duration: Int = 0,
    val minBufferTime: Double = 1.5,
    val video: List<DashStream>? = null,
    val audio: List<DashStream>? = null,
    val dolby: DashDolby? = null,
    val flac: DashFlac? = null
)

data class DashStream(
    val id: Int = 0,
    val baseUrl: String = "",
    val base_url: String = "",
    val backupUrl: List<String>? = null,
    val backup_url: List<String>? = null,
    val bandwidth: Int = 0,
    val mimeType: String = "",
    val mime_type: String = "",
    val codecs: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: String = "",
    val frame_rate: String = "",
    val codecid: Int = 0
) {
    fun getUrl(): String = baseUrl.ifEmpty { base_url }
    fun getBackupUrls(): List<String> = (backupUrl ?: backup_url ?: emptyList())
}

data class DashDolby(
    val type: Int = 0,
    val audio: List<DashStream>? = null
)

data class DashFlac(
    val display: Boolean = false,
    val audio: DashStream? = null
)

data class QualityOption(
    val quality: Int,
    val description: String
)
