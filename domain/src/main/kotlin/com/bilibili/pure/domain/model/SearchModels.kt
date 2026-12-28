package com.bilibili.pure.domain.model

data class SearchVideoItem(
    val bvid: String,
    val aid: Long,
    val title: String,
    val pic: String,
    val author: String,
    val playCount: Long,
    val danmakuCount: Long,
    val pubdate: Long,
    val duration: String,
    val description: String,
    val authorAvatar: String? = null,
    val authorId: Long = 0
)
