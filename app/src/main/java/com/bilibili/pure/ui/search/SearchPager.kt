package com.bilibili.pure.ui.search

import com.bilibili.pure.data.model.SearchVideoItem
import com.bilibili.pure.ui.common.QueryRunner
import com.bilibili.pure.util.cleanHtmlText
import com.bilibili.pure.util.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

fun interface VideoSearch {
    suspend fun search(keyword: String, page: Int, order: String): Result<Pair<List<SearchVideoItem>, Int>>
}

internal class SearchPager(
    scope: CoroutineScope,
    private val source: VideoSearch,
    private val state: MutableStateFlow<SearchUiState>,
    private val recordQuery: (String) -> List<String>,
    private val debounceMillis: Long = 500L
) {
    private val requests = QueryRunner(scope)

    fun clear() {
        requests.cancel()
        state.value = SearchUiState(sortBy = state.value.sortBy, searchHistory = state.value.searchHistory)
    }

    fun search() {
        val keyword = state.value.query.trim()
        if (keyword.isEmpty()) return clear()
        state.value = state.value.copy(
            submittedQuery = keyword,
            results = emptyList(),
            isLoading = true,
            isLoadingMore = false,
            hasMore = false,
            currentPage = 1,
            error = null
        )
        requestPage(1)
    }

    fun loadMore() {
        val snapshot = state.value
        if (snapshot.isLoading || snapshot.isLoadingMore || !snapshot.hasMore) return
        state.value = snapshot.copy(isLoadingMore = true, error = null)
        requestPage(snapshot.currentPage + 1)
    }

    private fun requestPage(page: Int) {
        // 输入框可以继续编辑，翻页只属于已提交的搜索。
        val keyword = state.value.submittedQuery
        val order = state.value.sortBy.value
        requests.submit(fetch = {
            if (page == 1) {
                delay(debounceMillis)
                state.value = state.value.copy(searchHistory = recordQuery(keyword))
            }
            source.search(keyword, page, order)
        }) { response ->
            val current = state.value.copy(isLoading = false, isLoadingMore = false)
            state.value = response.fold(
                onSuccess = { (items, pages) ->
                    val seen = current.results.mapTo(mutableSetOf()) { it.bvid }
                    val additions = items.filter { it.bvid.isNotBlank() && seen.add(it.bvid) }
                        .map { it.copy(
                            title = cleanHtmlText(it.title),
                            author = cleanHtmlText(it.author),
                            description = cleanHtmlText(it.description),
                            duration = formatDuration(it.duration)
                        ) }
                    current.copy(
                        results = current.results + additions,
                        currentPage = page,
                        hasMore = page < pages && additions.isNotEmpty()
                    )
                },
                onFailure = { current.copy(error = it.message ?: "未知错误") }
            )
        }
    }
}
