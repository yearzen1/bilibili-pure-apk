package com.bilibili.pure.data.model

internal fun FollowingItem.toDomain() = com.bilibili.pure.domain.model.FollowingItem(
    mid = mid,
    uname = uname.orEmpty(),
    face = face.orEmpty(),
    sign = sign.orEmpty(),
    attribute = attribute
)

internal fun RelationStat.toDomain() = com.bilibili.pure.domain.model.RelationStat(
    mid = mid,
    following = following,
    follower = follower
)

internal fun SpaceAccInfo.toDomain() = com.bilibili.pure.domain.model.SpaceAccInfo(
    mid = mid,
    name = name.orEmpty(),
    face = face.orEmpty(),
    sign = sign.orEmpty(),
    attribute = attribute
)

internal fun NavInfo.toDomain() = com.bilibili.pure.domain.model.NavInfo(
    isLogin = isLogin,
    mid = mid,
    uname = uname.orEmpty(),
    face = face.orEmpty()
)

internal fun UserCardData.toDomain() = com.bilibili.pure.domain.model.UserCardData(
    card = card?.toDomain(),
    following = following,
    archive_count = archive_count,
    follower = follower
)

internal fun UserCardInfo.toDomain() = com.bilibili.pure.domain.model.UserCardInfo(
    mid = mid,
    name = name.orEmpty(),
    face = face.orEmpty(),
    sign = sign.orEmpty()
)
