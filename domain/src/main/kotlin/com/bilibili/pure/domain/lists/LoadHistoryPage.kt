package com.bilibili.pure.domain.lists

import com.bilibili.pure.domain.model.HistoryItem
import com.bilibili.pure.domain.model.HistoryPage
import com.bilibili.pure.domain.model.HistorySearchItem
import com.bilibili.pure.domain.model.VideoOwner
import com.bilibili.pure.domain.model.VideoStat
import com.bilibili.pure.domain.port.HistoryPort

class LoadHistoryPage(private val history: HistoryPort) {
    suspend operator fun invoke(keyword: String, page: Int): Result<List<HistoryItem>> =
        if (keyword.isBlank()) history.getHistory(page = page)
        else history.searchHistory(keyword, page).map { it.asPlayableHistory() }
}

/** 搜索历史可能包含非视频记录，只有含 BVID 的结果才能进入视频详情页。 */
fun List<HistorySearchItem>.asPlayableHistory(): List<HistoryItem> = mapNotNull { row ->
    val video = row.history?.takeIf { it.bvid.isNotBlank() } ?: return@mapNotNull null
    HistoryItem(
        bvid = video.bvid,
        aid = video.oid,
        title = row.title,
        pic = row.cover,
        owner = VideoOwner(mid = row.authorMid, name = row.authorName, face = row.authorFace.orEmpty()),
        stat = VideoStat(),
        duration = row.duration,
        progress = row.progress,
        viewAt = row.viewAt,
        cid = video.cid,
        page = HistoryPage(page = video.page, part = video.part, cid = video.cid),
        videos = row.videos
    )
}
