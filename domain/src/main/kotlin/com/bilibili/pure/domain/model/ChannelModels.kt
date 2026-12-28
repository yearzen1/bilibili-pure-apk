package com.bilibili.pure.domain.model

data class SpaceSeasonsData(
    val itemsLists: SeasonsItemsLists? = null
)

data class SeasonsItemsLists(
    val seasonsList: List<SeasonSummary>? = null
)

data class SeasonSummary(
    val meta: SeasonMeta? = null,
    val archives: List<SeasonArchiveItem>? = null
)

data class SeasonMeta(
    val seasonId: Long = 0,
    val name: String = "",
    val cover: String = "",
    val total: Int = 0,
    val description: String = ""
)

data class SeasonArchiveData(
    val archives: List<SeasonArchiveItem>? = null,
    val meta: SeasonMeta? = null
)

data class SeasonArchiveItem(
    val bvid: String = "",
    val title: String = "",
    val pic: String = "",
    val duration: Long = 0,
    val pubdate: Long = 0,
    val stat: VideoStat? = null
)
