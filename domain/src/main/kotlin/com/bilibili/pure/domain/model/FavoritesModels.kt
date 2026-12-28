package com.bilibili.pure.domain.model

data class FavFolder(
    val id: Long,
    val title: String,
    val mediaCount: Int,
    val cover: String? = null,
    val upper: FavFolderOwner? = null,
    val attr: Int = 0,
    val favState: Int = 0
)

data class FavFolderOwner(
    val mid: Long,
    val name: String,
    val face: String? = null
)

data class FavFolderInfo(
    val id: Long = 0,
    val title: String = "",
    val intro: String? = null,
    val mediaCount: Int = 0,
    val attr: Int = 0
)

data class FavResourceItem(
    val id: Long,
    val type: Int,
    val title: String,
    val cover: String,
    val upper: FavResourceUpper,
    val cntInfo: FavResourceCntInfo? = null,
    val duration: Long = 0,
    val pubtime: Long = 0,
    val bvid: String = "",
    val aid: Long = 0
)

data class FavResourceUpper(
    val mid: Long,
    val name: String,
    val face: String? = null
)

data class FavResourceCntInfo(
    val play: Long = 0,
    val danmaku: Long = 0,
    val collect: Long = 0
)
