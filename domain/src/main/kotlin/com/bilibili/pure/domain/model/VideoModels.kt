package com.bilibili.pure.domain.model

data class VideoInfo(
    val bvid: String,
    val aid: Long,
    val title: String,
    val pic: String,
    val desc: String,
    val owner: VideoOwner,
    val stat: VideoStat,
    val cid: Long,
    val tid: Long = 0,
    val tname: String = "",
    val videos: Int = 1,
    val pubdate: Long = 0,
    val pages: List<VideoPage>? = null,
    val ugcSeason: UgcSeason? = null
)

data class VideoOwner(
    val mid: Long,
    val name: String,
    val face: String
)

data class VideoStat(
    val view: Long = 0,
    val like: Long = 0,
    val coin: Long = 0,
    val favorite: Long = 0,
    val danmaku: Long = 0,
    val reply: Long = 0,
    val share: Long = 0
)

data class VideoPage(
    val cid: Long,
    val page: Int,
    val part: String,
    val duration: Long
)

data class UgcSeason(
    val id: Long = 0,
    val title: String = "",
    val cover: String = "",
    val intro: String = "",
    val sections: List<UgcSeasonSection>? = null
)

data class UgcSeasonSection(
    val id: Long = 0,
    val title: String = "",
    val episodes: List<UgcSeasonEpisode>? = null
)

data class UgcSeasonEpisode(
    val aid: Long = 0,
    val bvid: String = "",
    val cid: Long = 0,
    val title: String = "",
    val arc: UgcSeasonEpisodeArc? = null,
    val page: UgcSeasonEpisodePage? = null
)

data class UgcSeasonEpisodeArc(
    val pic: String = "",
    val title: String = "",
    val pubdate: Long = 0,
    val duration: Long = 0,
    val stat: VideoStat? = null
)

data class UgcSeasonEpisodePage(
    val page: Int = 1,
    val part: String = "",
    val cid: Long = 0,
    val duration: Long = 0
)
