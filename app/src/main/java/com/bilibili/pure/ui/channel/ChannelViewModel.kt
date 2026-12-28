package com.bilibili.pure.ui.channel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.model.SeasonArchiveItem
import com.bilibili.pure.data.model.SeasonMeta
import com.bilibili.pure.data.model.SeasonSummary
import com.bilibili.pure.data.model.SpaceAccInfo
import com.bilibili.pure.data.model.UserCardData
import com.bilibili.pure.data.model.UserSpacePage
import com.bilibili.pure.data.model.UserVideoItem
import com.bilibili.pure.data.repository.ChannelRepository
import com.bilibili.pure.ui.common.QueryRunner
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ChannelViewMode { VIDEOS, SEASONS, SEASON_DETAIL, SEARCH }

data class ChannelUiState(
    val mid: Long = 0,
    val videos: List<UserVideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
    val pageFailed: Boolean = false,
    val loadingMore: Boolean = false,
    val spaceAccInfo: SpaceAccInfo? = null,
    val userCard: UserCardData? = null,
    val isLoggedIn: Boolean = false,
    val isFollowed: Boolean = false,
    val isTogglingFollow: Boolean = false,
    val followStatusLoading: Boolean = false,
    val viewMode: ChannelViewMode = ChannelViewMode.VIDEOS,
    val seasons: List<SeasonSummary> = emptyList(),
    val seasonVideos: List<SeasonArchiveItem> = emptyList(),
    val seasonMeta: SeasonMeta? = null,
    val isLoadingSeasons: Boolean = false,
    val isLoadingSeason: Boolean = false,
    val seasonError: String? = null,
    val searchKeyword: String = "",
    val searching: Boolean = false,
    val searchVideos: List<UserVideoItem> = emptyList(),
    val searchSeasons: List<SeasonSummary> = emptyList(),
    val preSearchMode: ChannelViewMode = ChannelViewMode.VIDEOS
)

class ChannelViewModel(
    private val repository: ChannelRepository = ChannelRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChannelUiState())
    private val searchRequests = QueryRunner(viewModelScope)
    private val seasonRequests = QueryRunner(viewModelScope)
    val uiState: StateFlow<ChannelUiState> = _uiState.asStateFlow()

    fun load(mid: Long) {
        if (mid == _uiState.value.mid) return
        searchRequests.cancel()
        seasonRequests.cancel()
        val isLoggedIn = BilibiliApi.loginCookies.isNotEmpty()
        Log.d(BilibiliApp.TAG, "ChannelVM: load mid=$mid isLoggedIn=$isLoggedIn")
        viewModelScope.launch {
            _uiState.value = ChannelUiState(
                mid = mid,
                isLoading = true,
                isLoggedIn = isLoggedIn,
                followStatusLoading = isLoggedIn
            )
            repository.getUserVideos(mid)
                .onSuccess { (videos, page) ->
                    if (mid != _uiState.value.mid) return@onSuccess
                    Log.d(BilibiliApp.TAG, "ChannelVM: loaded ${videos.size} videos")
                    val defaultInfo = videos.firstOrNull()?.let { video ->
                        SpaceAccInfo(
                            mid = video.mid,
                            name = video.author,
                            face = "",
                            sign = "",
                            attribute = 0
                        )
                    }
                    _uiState.value = _uiState.value.copy(
                        mid = mid,
                        videos = videos.distinctBy { it.bvid },
                        spaceAccInfo = defaultInfo,
                        isLoading = false,
                        currentPage = 1,
                        hasMore = page?.let { it.pn * it.ps < it.count } ?: false,
                        isLoggedIn = isLoggedIn
                    )
                    loadSpaceInfo(mid)
                }
                .onFailure { e ->
                    Log.e(BilibiliApp.TAG, "ChannelVM: load failed", e)
                    if (mid != _uiState.value.mid) return@onFailure
                    _uiState.value = _uiState.value.copy(error = e.message, isLoading = false, followStatusLoading = false)
                }
        }
    }

    private suspend fun loadSpaceInfo(mid: Long) {
        repository.getUserCard(mid)
            .onSuccess { card ->
                if (_uiState.value.mid != mid) return@onSuccess
                val info = card.card?.let {
                    SpaceAccInfo(mid = it.mid, name = it.name, face = it.face, sign = it.sign, attribute = 0)
                }
                _uiState.value = _uiState.value.copy(
                    spaceAccInfo = info ?: _uiState.value.spaceAccInfo,
                    userCard = card,
                    isFollowed = card.following,
                    followStatusLoading = false
                )
            }
            .onFailure {
                Log.e(BilibiliApp.TAG, "ChannelVM: loadSpaceInfo failed", it)
            }
        if (_uiState.value.mid != mid || !_uiState.value.isLoggedIn) return
        repository.checkRelation(mid)
            .onSuccess { followed ->
                if (_uiState.value.mid != mid) return@onSuccess
                _uiState.value = _uiState.value.copy(
                    isFollowed = followed,
                    followStatusLoading = false
                )
            }
            .onFailure { e ->
                if (_uiState.value.mid != mid) return@onFailure
                Log.e(BilibiliApp.TAG, "ChannelVM: checkRelation also failed", e)
                _uiState.value = _uiState.value.copy(followStatusLoading = false)
            }
    }

    fun toggleFollow() {
        val state = _uiState.value
        if (state.isTogglingFollow) return
        _uiState.value = state.copy(isTogglingFollow = true)
        viewModelScope.launch {
            val act = if (state.isFollowed) 2 else 1
            repository.modifyRelation(fid = state.mid, act = act)
                .onSuccess {
                    if (_uiState.value.mid != state.mid) return@onSuccess
                    _uiState.value = _uiState.value.copy(
                        isFollowed = !state.isFollowed,
                        isTogglingFollow = false
                    )
                }
                .onFailure { e ->
                    if (_uiState.value.mid != state.mid) return@onFailure
                    Log.e(BilibiliApp.TAG, "ChannelVM: toggleFollow failed", e)
                    _uiState.value = _uiState.value.copy(isTogglingFollow = false)
                }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.loadingMore || state.isLoading || !state.hasMore || state.viewMode != ChannelViewMode.VIDEOS) return
        val nextPage = state.currentPage + 1
        viewModelScope.launch {
            _uiState.value = state.copy(loadingMore = true, pageFailed = false)
            repository.getUserVideos(state.mid, page = nextPage)
                .onSuccess { (videos, page) ->
                    if (state.mid != _uiState.value.mid) return@onSuccess
                    val merged = (state.videos + videos).distinctBy { it.bvid }
                    _uiState.value = _uiState.value.copy(
                        videos = merged,
                        currentPage = nextPage,
                        hasMore = merged.size > state.videos.size && page != null && page.pn * page.ps < page.count,
                        loadingMore = false
                    )
                }
                .onFailure {
                    if (state.mid != _uiState.value.mid) return@onFailure
                    _uiState.value = _uiState.value.copy(loadingMore = false, pageFailed = true)
                }
        }
    }

    fun switchMode(mode: ChannelViewMode) {
        if (mode == _uiState.value.viewMode) return
        if (mode == ChannelViewMode.SEASONS &&
            _uiState.value.seasons.isEmpty() &&
            !_uiState.value.isLoadingSeasons
        ) {
            loadSeasons()
        }
        _uiState.value = _uiState.value.copy(viewMode = mode, seasonError = null)
    }

    private fun loadSeasons() {
        val mid = _uiState.value.mid
        _uiState.value = _uiState.value.copy(isLoadingSeasons = true, seasonError = null)
        viewModelScope.launch {
            val allSeasons = mutableListOf<SeasonSummary>()
            var page = 1
            var hasMore = true
            while (hasMore) {
                val result = repository.getSpaceSeasons(mid, page)
                if (_uiState.value.mid != mid) return@launch
                if (result.isFailure) {
                    _uiState.value = _uiState.value.copy(
                        isLoadingSeasons = false,
                        seasonError = result.exceptionOrNull()?.message
                    )
                    return@launch
                }
                val seasons = result.getOrNull()?.itemsLists?.seasonsList ?: emptyList()
                allSeasons.addAll(seasons)
                hasMore = seasons.size >= 20
                page++
            }
            _uiState.value = _uiState.value.copy(seasons = allSeasons, isLoadingSeasons = false)
        }
    }

    fun openSeason(seasonId: Long, firstBvid: String? = null) {
        val mid = _uiState.value.mid
        _uiState.value = _uiState.value.copy(
            viewMode = ChannelViewMode.SEASON_DETAIL,
            isLoadingSeason = true,
            seasonError = null
        )
        seasonRequests.submit(fetch = {
            if (!firstBvid.isNullOrBlank()) {
                repository.getSeasonArchivesViaView(firstBvid)
            } else {
                repository.getSeasonArchives(mid, seasonId).map { it.archives.orEmpty() to it.meta }
            }
        }) { result ->
            result.onSuccess { (videos, meta) ->
                _uiState.value = _uiState.value.copy(
                    seasonVideos = videos.distinctBy { it.bvid },
                    seasonMeta = meta,
                    isLoadingSeason = false
                )
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(isLoadingSeason = false, seasonError = e.message)
            }
        }
    }

    fun backFromSeason() {
        seasonRequests.cancel()
        _uiState.value = _uiState.value.copy(
            viewMode = ChannelViewMode.SEASONS, isLoadingSeason = false, seasonError = null
        )
    }

    fun search(keyword: String) {
        val kw = keyword.trim()
        if (kw.isBlank()) return
        val mid = _uiState.value.mid
        val pre = if (_uiState.value.viewMode == ChannelViewMode.SEARCH) {
            _uiState.value.preSearchMode
        } else {
            _uiState.value.viewMode
        }
        _uiState.value = _uiState.value.copy(
            viewMode = ChannelViewMode.SEARCH,
            searchKeyword = kw,
            preSearchMode = pre,
            searching = true,
            seasonError = null
        )
        searchRequests.submit(fetch = {
            val vidResult = repository.searchChannelVideos(mid, kw)
            currentCoroutineContext().ensureActive()
            val seasons = if (_uiState.value.seasons.isEmpty()) {
                repository.getSpaceSeasons(mid).getOrNull()?.itemsLists?.seasonsList ?: emptyList()
            } else {
                _uiState.value.seasons
            }
            vidResult to seasons
        }) { (vidResult, seasons) ->
            val matchedSeasons = seasons.filter {
                it.meta?.name?.contains(kw, ignoreCase = true) == true
            }
            vidResult.onSuccess { (videos, _) ->
                _uiState.value = _uiState.value.copy(
                    searchVideos = videos.distinctBy { it.bvid },
                    searchSeasons = matchedSeasons,
                    searching = false
                )
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    searchVideos = emptyList(),
                    searchSeasons = matchedSeasons,
                    searching = false,
                    seasonError = e.message
                )
            }
        }
    }

    fun clearSearch() {
        searchRequests.cancel()
        _uiState.value = _uiState.value.copy(
            searching = false,
            seasonError = null,
            viewMode = _uiState.value.preSearchMode,
            searchKeyword = "",
            searchVideos = emptyList(),
            searchSeasons = emptyList()
        )
    }
}
