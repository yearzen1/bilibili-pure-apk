package com.bilibili.pure.data.model

internal fun SpaceSeasonsData.toDomain() = com.bilibili.pure.domain.model.SpaceSeasonsData(
    itemsLists = itemsLists?.toDomain()
)

internal fun SeasonsItemsLists.toDomain() = com.bilibili.pure.domain.model.SeasonsItemsLists(
    seasonsList = seasonsList?.map { it.toDomain() }
)

internal fun SeasonSummary.toDomain() = com.bilibili.pure.domain.model.SeasonSummary(
    meta = meta?.toDomain(),
    archives = archives?.map { it.toDomain() }
)

internal fun SeasonMeta.toDomain() = com.bilibili.pure.domain.model.SeasonMeta(
    seasonId = seasonId,
    name = name.orEmpty(),
    cover = cover.orEmpty(),
    total = total,
    description = description.orEmpty()
)

internal fun SeasonArchiveData.toDomain() = com.bilibili.pure.domain.model.SeasonArchiveData(
    archives = archives?.map { it.toDomain() },
    meta = meta?.toDomain()
)

internal fun SeasonArchiveItem.toDomain() = com.bilibili.pure.domain.model.SeasonArchiveItem(
    bvid = bvid.orEmpty(),
    title = title.orEmpty(),
    pic = pic.orEmpty(),
    duration = duration,
    pubdate = pubdate,
    stat = stat?.toDomain()
)
