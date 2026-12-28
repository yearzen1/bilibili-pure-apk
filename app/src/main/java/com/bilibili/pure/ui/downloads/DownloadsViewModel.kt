package com.bilibili.pure.ui.downloads

import androidx.lifecycle.ViewModel
import com.bilibili.pure.domain.download.DownloadPort
import com.bilibili.pure.domain.download.DownloadStart
import com.bilibili.pure.domain.model.DownloadInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DownloadGroup(
    val bvid: String,
    val title: String,
    val cover: String,
    val downloads: List<DownloadInfo>
)

sealed class DownloadListItem {
    data class Group(val group: DownloadGroup) : DownloadListItem()
    data class Single(val download: DownloadInfo) : DownloadListItem()
}

internal fun filterDownloadItems(items: List<DownloadListItem>, query: String): List<DownloadListItem> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return items
    return items.filter { item ->
        when (item) {
            is DownloadListItem.Single -> matchesDownload(item.download, q)
            is DownloadListItem.Group ->
                item.group.title.lowercase().contains(q) ||
                    item.group.downloads.any { matchesDownload(it, q) }
        }
    }
}

private fun matchesDownload(download: DownloadInfo, query: String): Boolean =
    download.title.lowercase().contains(query) || download.part.lowercase().contains(query)

class DownloadsViewModel(private val downloads: DownloadPort) : ViewModel() {
    private val _items = MutableStateFlow<List<DownloadListItem>>(emptyList())
    val items: StateFlow<List<DownloadListItem>> = _items.asStateFlow()

    private val unsubscribe = downloads.observeChanges(::load)

    override fun onCleared() {
        unsubscribe()
        super.onCleared()
    }

    fun load() {
        val grouped = downloads.getDownloads().groupBy { it.bvid }
        val items = mutableListOf<DownloadListItem>()

        for ((bvid, group) in grouped) {
            if (group.size > 1) {
                val sorted = group.sortedBy { it.page }
                items.add(
                    DownloadListItem.Group(
                        DownloadGroup(
                            bvid = bvid,
                            title = sorted.first().title,
                            cover = sorted.first().cover,
                            downloads = sorted
                        )
                    )
                )
            } else {
                items.add(DownloadListItem.Single(group.first()))
            }
        }

        _items.value = items
    }

    fun deleteDownload(download: DownloadInfo) {
        downloads.deleteDownload(download.id)
    }

    fun deleteGroup(group: DownloadGroup) {
        group.downloads.forEach { downloads.deleteDownload(it.id) }
    }

    fun pauseDownload(download: DownloadInfo) {
        downloads.pauseDownload(download.id)
    }

    fun resumeDownload(download: DownloadInfo): String? =
        when (downloads.resumeDownload(download.id)) {
            DownloadStart.ServiceUnavailable -> DownloadStart.ServiceUnavailable.message
            DownloadStart.Skipped, is DownloadStart.Queued -> null
        }

    fun clearCompleted() {
        downloads.clearCompleted()
    }
}
