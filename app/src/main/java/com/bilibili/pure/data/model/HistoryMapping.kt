package com.bilibili.pure.data.model

internal fun HistoryPage.toDomain() = com.bilibili.pure.domain.model.HistoryPage(
    page = page,
    part = part.orEmpty(),
    duration = duration,
    cid = cid
)

internal fun HistoryItem.toDomain() = com.bilibili.pure.domain.model.HistoryItem(
    bvid = bvid.orEmpty(),
    aid = aid,
    title = title.orEmpty(),
    pic = pic,
    owner = owner?.toDomain() ?: com.bilibili.pure.domain.model.VideoOwner(0L, "", ""),
    stat = stat?.toDomain() ?: com.bilibili.pure.domain.model.VideoStat(),
    duration = duration,
    progress = progress,
    viewAt = viewAt,
    cid = cid,
    page = page?.toDomain(),
    videos = videos
)

internal fun HistorySearchItem.toDomain() = com.bilibili.pure.domain.model.HistorySearchItem(
    title = title.orEmpty(),
    cover = cover,
    authorName = authorName.orEmpty(),
    authorFace = authorFace,
    authorMid = authorMid,
    history = history?.toDomain(),
    videos = videos,
    duration = duration,
    progress = progress,
    viewAt = viewAt
)

internal fun SearchHistoryInfo.toDomain() = com.bilibili.pure.domain.model.SearchHistoryInfo(
    oid = oid,
    bvid = bvid.orEmpty(),
    page = page,
    cid = cid,
    part = part.orEmpty()
)
