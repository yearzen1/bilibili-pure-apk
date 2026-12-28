package com.bilibili.pure.data.model

internal fun VideoInfo.toDomain() = com.bilibili.pure.domain.model.VideoInfo(
    bvid = bvid.orEmpty(),
    aid = aid,
    title = title.orEmpty(),
    pic = pic.orEmpty(),
    desc = desc.orEmpty(),
    owner = owner?.toDomain() ?: com.bilibili.pure.domain.model.VideoOwner(0L, "", ""),
    stat = stat?.toDomain() ?: com.bilibili.pure.domain.model.VideoStat(),
    cid = cid,
    tid = tid,
    tname = tname.orEmpty(),
    videos = videos,
    pubdate = pubdate,
    pages = pages?.map { it.toDomain() },
    ugcSeason = ugcSeason?.toDomain()
)

internal fun VideoOwner.toDomain() = com.bilibili.pure.domain.model.VideoOwner(
    mid = mid,
    name = name.orEmpty(),
    face = face.orEmpty()
)

internal fun VideoStat.toDomain() = com.bilibili.pure.domain.model.VideoStat(
    view = view,
    like = like,
    coin = coin,
    favorite = favorite,
    danmaku = danmaku,
    reply = reply,
    share = share
)

internal fun VideoPage.toDomain() = com.bilibili.pure.domain.model.VideoPage(
    cid = cid,
    page = page,
    part = part.orEmpty(),
    duration = duration
)

internal fun UgcSeason.toDomain() = com.bilibili.pure.domain.model.UgcSeason(
    id = id,
    title = title.orEmpty(),
    cover = cover.orEmpty(),
    intro = intro.orEmpty(),
    sections = sections?.map { it.toDomain() }
)

internal fun UgcSeasonSection.toDomain() = com.bilibili.pure.domain.model.UgcSeasonSection(
    id = id,
    title = title.orEmpty(),
    episodes = episodes?.map { it.toDomain() }
)

internal fun UgcSeasonEpisode.toDomain() = com.bilibili.pure.domain.model.UgcSeasonEpisode(
    aid = aid,
    bvid = bvid.orEmpty(),
    cid = cid,
    title = title.orEmpty(),
    arc = arc?.toDomain(),
    page = page?.toDomain()
)

internal fun UgcSeasonEpisodeArc.toDomain() = com.bilibili.pure.domain.model.UgcSeasonEpisodeArc(
    pic = pic.orEmpty(),
    title = title.orEmpty(),
    pubdate = pubdate,
    duration = duration,
    stat = stat?.toDomain()
)

internal fun UgcSeasonEpisodePage.toDomain() = com.bilibili.pure.domain.model.UgcSeasonEpisodePage(
    page = page,
    part = part.orEmpty(),
    cid = cid,
    duration = duration
)
