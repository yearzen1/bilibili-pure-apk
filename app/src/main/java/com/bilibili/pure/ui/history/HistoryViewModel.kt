package com.bilibili.pure.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.data.model.HistoryItem
import com.bilibili.pure.data.model.HistorySearchItem
import com.bilibili.pure.data.model.HistoryPage
import com.bilibili.pure.data.model.VideoOwner
import com.bilibili.pure.data.model.VideoStat
import com.bilibili.pure.data.repository.BilibiliRepository
import com.bilibili.pure.ui.common.QueryRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class HistoryUiState(
    val items: List<HistoryItem> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val currentPage: Int = 1,
    val hasMore: Boolean = false
)

class HistoryViewModel(
    private val repository: BilibiliRepository = BilibiliRepository()
) : ViewModel() {

    private val pager = HistoryPager(viewModelScope) { keyword, page ->
        if (keyword.isEmpty()) {
            if (page == 1) repository.clearHistoryCache()
            repository.getHistory(page = page)
        } else {
            repository.searchHistory(keyword, page).map { list -> list.map { it.toHistoryItem() }.filter { it.bvid.isNotBlank() } }
        }
    }

    val uiState = pager.uiState

    fun loadHistory() = pager.loadHistory()

    fun loadMore() = pager.loadMore()

    fun setSearchQuery(query: String) = pager.setSearchQuery(query)

    private fun HistorySearchItem.toHistoryItem() = HistoryItem(
        bvid = history?.bvid ?: "",
        aid = history?.oid ?: 0,
        title = title,
        pic = cover,
        owner = VideoOwner(mid = authorMid, name = authorName, face = authorFace ?: ""),
        stat = VideoStat(),
        duration = duration,
        progress = progress,
        viewAt = viewAt,
        cid = history?.cid ?: 0,
        page = history?.let { HistoryPage(page = it.page, part = it.part) },
        videos = videos
    )
}

internal class HistoryPager(
    scope: CoroutineScope,
    private val debounceMillis: Long = 300L,
    private val loadPage: suspend (String, Int) -> Result<List<HistoryItem>>
) {
    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    private val pages = QueryRunner(scope)
    private var normalHistory: HistoryUiState? = null

    fun loadHistory() {
        if (_uiState.value.searchQuery.isNotBlank()) return
        _uiState.value = HistoryUiState(isLoading = true)
        requestPage(1)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        _uiState.value = state.copy(isLoadingMore = true, error = null)
        requestPage(state.currentPage + 1)
    }

    fun setSearchQuery(query: String) {
        val state = _uiState.value
        if (query.isBlank()) {
            if (state.searchQuery.isBlank()) return
            pages.cancel()
            val previous = normalHistory
            normalHistory = null
            if (previous == null) {
                // 首屏未完成就开始搜索时，旧首屏请求已被取消，需重新请求。
                _uiState.value = HistoryUiState()
                loadHistory()
            } else {
                _uiState.value = previous
            }
            return
        }
        if (state.searchQuery.isBlank() && !state.isLoading) {
            normalHistory = state.copy(isLoadingMore = false)
        }
        _uiState.value = HistoryUiState(searchQuery = query, isLoading = true)
        requestPage(1)
    }

    private fun requestPage(page: Int) {
        val state = _uiState.value
        val keyword = state.searchQuery.trim()
        pages.submit(fetch = {
            if (page == 1 && keyword.isNotEmpty()) delay(debounceMillis)
            loadPage(keyword, page)
        }) { response ->
            val settled = state.copy(isLoading = false, isLoadingMore = false)
            _uiState.value = response.fold(
                onSuccess = { items ->
                    val merged = (state.items + items).distinctBy { it.bvid to it.viewAt }
                    // 搜索接口没有可靠的总页数，返回空页或重复页时停止。
                    settled.copy(
                        items = merged,
                        currentPage = page,
                        hasMore = merged.size > state.items.size && (keyword.isNotEmpty() || items.size >= 20)
                    )
                },
                onFailure = { settled.copy(error = it.message ?: "加载失败") }
            )
        }
    }
}
