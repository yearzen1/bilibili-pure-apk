package com.bilibili.pure.ui.channel

import com.bilibili.pure.domain.model.*
import com.bilibili.pure.domain.port.ChannelPort
import com.bilibili.pure.domain.port.FavoritePort
import com.bilibili.pure.domain.port.SessionPort
import com.bilibili.pure.ui.favorites.FavoritesViewModel
import com.bilibili.pure.ui.following.FollowingListViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.*
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ListQueryTest {
    private val sessions = object : SessionPort {
        override val uid = "12"
        override fun login(cookies: Map<String, String?>) = error("unexpected login")
        override fun logout() = error("unexpected logout")
    }

    private fun testLists(test: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            test()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun lateFolderPageCannotAppendToAnotherFolder() = testLists {
        val favorites = object : FavoritePort {
            val calls = mutableListOf<Pair<Long, Int>>()
            override suspend fun getFavResources(mediaId: Long, page: Int, keyword: String?): Result<Pair<List<FavResourceItem>, Boolean>> {
                calls += mediaId to page
                if (page == 2) withContext(NonCancellable) { delay(1000) }
                val item = FavResourceItem(mediaId * 10 + page, 2, "title", "", FavResourceUpper(1, "up"))
                return Result.success(listOf(item) to (page == 1))
            }
            override suspend fun getFavFolders(upMid: Long, rid: Long?) = error("unexpected")
            override suspend fun addFavFolder(title: String, intro: String, privacy: Int) = error("unexpected")
            override suspend fun editFavFolder(mediaId: Long, title: String, intro: String, privacy: Int) = error("unexpected")
            override suspend fun deleteFavFolders(mediaIds: List<Long>) = error("unexpected")
            override suspend fun getFavFolderInfo(mediaId: Long) = error("unexpected")
            override suspend fun checkFavoured(aid: Long) = error("unexpected")
            override suspend fun dealFavResource(rid: Long, addMediaIds: String, delMediaIds: String) = error("unexpected")
        }
        val vm = FavoritesViewModel(favorites, sessions)
        vm.selectFolder(FavFolder(1, "A", 2))
        runCurrent()
        vm.loadMore()
        runCurrent()
        assertTrue(vm.uiState.value.isLoadingMore)
        vm.backToFolders()
        vm.selectFolder(FavFolder(2, "B", 2))
        advanceUntilIdle()
        assertEquals(listOf(1L to 1, 1L to 2, 2L to 1), favorites.calls)
        val state = vm.uiState.value
        assertEquals(listOf(21L), state.resources.map { it.id })
        assertEquals(1, state.currentPage)
        assertTrue(state.hasMore)
        assertFalse(state.isLoadingMore || state.isLoadingResources)
        assertNull(state.error)
    }

    @Test fun lateFollowingFailureCannotReplaceNewResults() = testLists {
        val vm = FollowingListViewModel(channels, sessions)
        vm.search("old")
        runCurrent()
        vm.search("new")
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals("new", state.items.single().uname)
        assertNull(state.error)
        assertFalse(state.isLoading)
    }

    @Test fun switchingAndClearingChannelSearchDiscardLateResponses() = testLists {
        val vm = ChannelViewModel(channels, sessions)
        vm.search("old")
        runCurrent()
        vm.search("new")
        advanceUntilIdle()
        assertEquals("new", vm.uiState.value.searchVideos.single().bvid)
        vm.search("old")
        runCurrent()
        vm.clearSearch()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.searchVideos.isEmpty())
        assertFalse(vm.uiState.value.searching)
        assertEquals(ChannelViewMode.VIDEOS, vm.uiState.value.viewMode)
    }

    private val channels = object : ChannelPort {
        override suspend fun searchChannelVideos(mid: Long, keyword: String, page: Int): Result<Pair<List<UserVideoItem>, UserSpacePage?>> {
            if (keyword == "old") withContext(NonCancellable) { delay(1000) }
            val video = UserVideoItem(keyword, 1, keyword, "", 0, 0, 0, "", mid, "up")
            return Result.success(listOf(video) to null)
        }
        override suspend fun getSpaceSeasons(mid: Long, pageNum: Int) = Result.success(SpaceSeasonsData())
        override suspend fun searchFollowings(vmid: Long, name: String, page: Int): Result<Pair<List<FollowingItem>, Int>> {
            if (name == "old") {
                withContext(NonCancellable) { delay(1000) }
                return Result.failure(IllegalStateException("late"))
            }
            return Result.success(listOf(FollowingItem(3, name, "")) to 1)
        }
        override suspend fun getUserVideos(mid: Long, page: Int) = error("unexpected")
        override suspend fun getSeasonArchives(mid: Long, seasonId: Long, pageNum: Int, sortReverse: Boolean?) = error("unexpected")
        override suspend fun getSeasonArchivesViaView(bvid: String) = error("unexpected")
        override suspend fun modifyRelation(fid: Long, act: Int) = error("unexpected")
        override suspend fun getFollowings(vmid: Long, page: Int) = error("unexpected")
        override suspend fun getRelationStat(vmid: Long) = error("unexpected")
        override suspend fun getSpaceAccInfo(mid: Long) = error("unexpected")
        override suspend fun getNavInfo() = error("unexpected")
        override suspend fun getUserCard(mid: Long) = error("unexpected")
        override suspend fun checkRelation(fid: Long) = error("unexpected")
    }
}
