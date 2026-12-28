package com.bilibili.pure.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.domain.model.SearchVideoItem
import com.bilibili.pure.domain.port.SearchPort
import com.bilibili.pure.domain.search.RecentSearches
import com.bilibili.pure.domain.search.SearchHistoryPort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SearchSortOption(
    val value: String,
    val label: String
)

object SearchSort {
    val options = listOf(
        SearchSortOption("", "综合"),
        SearchSortOption("click", "最多播放"),
        SearchSortOption("pubdate", "最新发布"),
        SearchSortOption("dm", "最多弹幕"),
        SearchSortOption("stow", "最多收藏")
    )
}

data class SearchUiState(
    val query: String = "",
    val duration: Int = 0,
    val submittedQuery: String = "",
    val results: List<SearchVideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
    val sortBy: SearchSortOption = SearchSort.options[0],
    val searchHistory: List<String> = emptyList()
)

class SearchViewModel(
    source: SearchPort,
    history: SearchHistoryPort
) : ViewModel() {

    private val historyManager = RecentSearches(history)

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val pager = SearchPager(viewModelScope, source, _uiState, historyManager::add)

    init {
        _uiState.value = _uiState.value.copy(searchHistory = historyManager.load())
    }

    fun onQueryChange(query: String) {
        if (query.isEmpty()) pager.clear()
        else _uiState.value = _uiState.value.copy(query = query)
    }

    fun setSortBy(sort: SearchSortOption) {
        if (sort.value == _uiState.value.sortBy.value) return
        _uiState.value = _uiState.value.copy(sortBy = sort)
        search()
    }

    fun setDuration(value: Int) {
        if (value == uiState.value.duration) return
        _uiState.value = uiState.value.copy(duration = value)
        search()
    }

    fun search() = pager.search()

    fun nextSort() {
        val current = _uiState.value.sortBy
        val index = SearchSort.options.indexOf(current)
        if (index < SearchSort.options.lastIndex) {
            setSortBy(SearchSort.options[index + 1])
        }
    }

    fun prevSort() {
        val current = _uiState.value.sortBy
        val index = SearchSort.options.indexOf(current)
        if (index > 0) {
            setSortBy(SearchSort.options[index - 1])
        }
    }

    fun loadMore() = pager.loadMore()

    fun clearHistory() {
        val cleared = historyManager.clear()
        _uiState.value = _uiState.value.copy(searchHistory = cleared)
    }

    fun removeFromHistory(query: String) {
        val updated = historyManager.remove(query)
        _uiState.value = _uiState.value.copy(searchHistory = updated)
    }

    fun searchFromHistory(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
        search()
    }

    fun clearResults() = pager.clear()
}
