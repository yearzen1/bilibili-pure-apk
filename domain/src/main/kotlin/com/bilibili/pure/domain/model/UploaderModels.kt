package com.bilibili.pure.domain.model

data class UserVideoItem(
    val bvid: String,
    val aid: Long,
    val title: String,
    val pic: String,
    val playCount: Long,
    val danmakuCount: Long,
    val pubdate: Long,
    val description: String,
    val mid: Long,
    val author: String,
    val duration: String = ""
)

data class UserSpacePage(
    val pn: Int = 1,
    val ps: Int = 30,
    val count: Int = 0
)
