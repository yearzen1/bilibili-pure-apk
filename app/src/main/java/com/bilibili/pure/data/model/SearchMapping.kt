package com.bilibili.pure.data.model

internal fun SearchVideoItem.toDomain() = com.bilibili.pure.domain.model.SearchVideoItem(
    bvid = bvid.orEmpty(),
    aid = aid,
    title = title.orEmpty(),
    pic = pic.orEmpty(),
    author = author.orEmpty(),
    playCount = playCount,
    danmakuCount = danmakuCount,
    pubdate = pubdate,
    duration = duration.orEmpty(),
    description = description.orEmpty(),
    authorAvatar = authorAvatar,
    authorId = authorId
)
