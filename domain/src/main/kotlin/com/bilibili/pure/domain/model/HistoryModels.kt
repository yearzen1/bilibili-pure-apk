package com.bilibili.pure.domain.model

data class HistoryPage(
    val page: Int = 1,
    val part: String = "",
    val duration: Long = 0,
    val cid: Long = 0
)

data class HistoryItem(
    val bvid: String,
    val aid: Long,
    val title: String,
    val pic: String? = null,
    val owner: VideoOwner,
    val stat: VideoStat,
    val duration: Long,
    val progress: Long,
    val viewAt: Long,
    val cid: Long = 0,
    val page: HistoryPage? = null,
    val videos: Int = 1
)

data class HistorySearchItem(
    val title: String = "",
    val cover: String? = null,
    val authorName: String = "",
    val authorFace: String? = null,
    val authorMid: Long = 0,
    val history: SearchHistoryInfo? = null,
    val videos: Int = 1,
    val duration: Long = 0,
    val progress: Long = 0,
    val viewAt: Long = 0
)

data class SearchHistoryInfo(
    val oid: Long = 0,
    val bvid: String = "",
    val page: Int = 1,
    val cid: Long = 0,
    val part: String = ""
)
