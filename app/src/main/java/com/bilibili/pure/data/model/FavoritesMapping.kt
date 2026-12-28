package com.bilibili.pure.data.model

internal fun FavFolder.toDomain() = com.bilibili.pure.domain.model.FavFolder(
    id = id,
    title = title.orEmpty(),
    mediaCount = mediaCount,
    cover = cover,
    upper = upper?.toDomain(),
    attr = attr,
    favState = favState
)

internal fun FavFolderOwner.toDomain() = com.bilibili.pure.domain.model.FavFolderOwner(
    mid = mid,
    name = name.orEmpty(),
    face = face
)

internal fun FavFolderInfo.toDomain() = com.bilibili.pure.domain.model.FavFolderInfo(
    id = id,
    title = title.orEmpty(),
    intro = intro,
    mediaCount = mediaCount,
    attr = attr
)

internal fun FavResourceItem.toDomain() = com.bilibili.pure.domain.model.FavResourceItem(
    id = id,
    type = type,
    title = title.orEmpty(),
    cover = cover.orEmpty(),
    upper = upper?.toDomain() ?: com.bilibili.pure.domain.model.FavResourceUpper(0L, ""),
    cntInfo = cntInfo?.toDomain(),
    duration = duration,
    pubtime = pubtime,
    bvid = bvid.orEmpty(),
    aid = aid
)

internal fun FavResourceUpper.toDomain() = com.bilibili.pure.domain.model.FavResourceUpper(
    mid = mid,
    name = name.orEmpty(),
    face = face
)

internal fun FavResourceCntInfo.toDomain() = com.bilibili.pure.domain.model.FavResourceCntInfo(
    play = play,
    danmaku = danmaku,
    collect = collect
)
