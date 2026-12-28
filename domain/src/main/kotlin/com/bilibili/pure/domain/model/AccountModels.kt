package com.bilibili.pure.domain.model

data class FollowingItem(
    val mid: Long,
    val uname: String,
    val face: String,
    val sign: String = "",
    val attribute: Int = 0
)

data class RelationStat(
    val mid: Long,
    val following: Int = 0,
    val follower: Int = 0
)

data class SpaceAccInfo(
    val mid: Long,
    val name: String,
    val face: String,
    val sign: String = "",
    val attribute: Int = 0
)

data class NavInfo(
    val isLogin: Boolean = false,
    val mid: Long = 0,
    val uname: String = "",
    val face: String = ""
)

data class UserCardData(
    val card: UserCardInfo? = null,
    val following: Boolean = false,
    val archive_count: Int = 0,
    val follower: Int = 0
)

data class UserCardInfo(
    val mid: Long = 0,
    val name: String = "",
    val face: String = "",
    val sign: String = ""
)
