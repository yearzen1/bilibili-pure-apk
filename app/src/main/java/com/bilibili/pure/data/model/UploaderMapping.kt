package com.bilibili.pure.data.model

internal fun UserVideoItem.toDomain() = com.bilibili.pure.domain.model.UserVideoItem(
    bvid = bvid.orEmpty(),
    aid = aid,
    title = title.orEmpty(),
    pic = pic.orEmpty(),
    playCount = playCount,
    danmakuCount = danmakuCount,
    pubdate = pubdate,
    description = description.orEmpty(),
    mid = mid,
    author = author.orEmpty(),
    duration = duration.orEmpty()
)

internal fun UserSpacePage.toDomain() = com.bilibili.pure.domain.model.UserSpacePage(
    pn = pn,
    ps = ps,
    count = count
)
