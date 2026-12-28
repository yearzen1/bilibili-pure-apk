package com.bilibili.pure.ui.following

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.model.FollowingItem
import com.bilibili.pure.data.repository.BilibiliRepository
import com.bilibili.pure.ui.common.QueryRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FollowingUiState(
    val items: List<FollowingItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val currentPage: Int = 1,
    val total: Int = 0,
    val loadingMore: Boolean = false,
    val pageFailed: Boolean = false,
    val searchQuery: String? = null
)

class FollowingListViewModel(
    private val repository: BilibiliRepository = BilibiliRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(FollowingUiState())
    val uiState: StateFlow<FollowingUiState> = _uiState.asStateFlow()

    private val pages = QueryRunner(viewModelScope)

    fun load() {
        if (_uiState.value.items.isNotEmpty() || _uiState.value.isLoading) return
        requestPage(1, _uiState.value.searchQuery)
    }

    fun search(name: String) = requestPage(1, name.trim().ifEmpty { null })

    fun clearSearch() = requestPage(1, null)

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.loadingMore || state.items.size >= state.total) return
        requestPage(state.currentPage + 1, state.searchQuery)
    }

    private fun requestPage(page: Int, keyword: String?) {
        val uid = BilibiliApi.parseSelfMid() ?: run {
            pages.cancel()
            _uiState.value = FollowingUiState(error = "未登录")
            return
        }
        _uiState.value = if (page == 1) {
            FollowingUiState(isLoading = true, searchQuery = keyword)
        } else {
            _uiState.value.copy(loadingMore = true, pageFailed = false)
        }
        pages.submit(fetch = {
            if (keyword == null) repository.getFollowings(uid, page)
            else repository.searchFollowings(uid, keyword, page)
        }) { response ->
            val state = _uiState.value.copy(isLoading = false, loadingMore = false)
            _uiState.value = response.fold(
                onSuccess = { (items, total) ->
                    val merged = (state.items + items).distinctBy { it.mid }
                    state.copy(
                        items = merged,
                        currentPage = page,
                        total = if (merged.size == state.items.size) merged.size else total
                    )
                },
                onFailure = { e ->
                    if (page == 1) state.copy(error = e.message ?: "加载失败")
                    else state.copy(pageFailed = true)
                }
            )
        }
    }

    fun unfollow(mid: Long) {
        viewModelScope.launch {
            repository.modifyRelation(fid = mid, act = 2)
                .onSuccess {
                    if (_uiState.value.items.none { it.mid == mid }) return@onSuccess
                    _uiState.value = _uiState.value.copy(
                        items = _uiState.value.items.filter { it.mid != mid },
                        total = maxOf(0, _uiState.value.total - 1)
                    )
                }
                .onFailure { e ->
                    Log.e(BilibiliApp.TAG, "unfollow failed", e)
                }
        }
    }
}
