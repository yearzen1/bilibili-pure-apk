package com.bilibili.pure.ui.search

import com.bilibili.pure.domain.model.SearchVideoItem
import com.bilibili.pure.domain.port.SearchPort
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SearchPagerTest {
    @Test fun suggestionsUseOnlyMatchingLocalTermsAndRemoveDuplicates() {
        val state = SearchUiState(query = "kt", searchHistory = listOf("Java", "Kt 教程"),
            results = listOf(video("KT3")))
        val recent = listOf(com.bilibili.pure.domain.player.RecentVideo("1", "Kt 教程", "", "", 10, 30, 0))
        assertEquals(listOf("Kt 教程", "<em>KT3</em>"), searchHints(state, recent))
        assertEquals(state.searchHistory, searchHints(state.copy(query = ""), recent))
    }

    @Test fun durationFilterIsAppliedToEveryPageAndResetWhenClearing() = runBlocking {
        val requests = mutableListOf<Pair<Int, Int>>()
        val source = object : SearchPort {
            override suspend fun search(keyword: String, page: Int, order: String?, duration: Int): Result<Pair<List<SearchVideoItem>, Int>> {
                requests += page to duration
                return Result.success(listOf(video(page.toString())) to 2)
            }
        }
        val state = MutableStateFlow(SearchUiState(query = "Kotlin", duration = 3))
        val pager = SearchPager(this, source, state, { listOf(it) }, 0)
        pager.search()
        yield()
        pager.loadMore()
        yield()
        assertEquals(listOf(1 to 3, 2 to 3), requests)
        pager.clear()
        assertEquals(0, state.value.duration)
    }

    private fun searchSource(
        fetch: suspend (String, Int, String?) -> Result<Pair<List<SearchVideoItem>, Int>>
    ) = object : SearchPort {
        override suspend fun search(keyword: String, page: Int, order: String?, duration: Int) = fetch(keyword, page, order)
    }

    private fun video(id: String) = SearchVideoItem(
        id, 1L, "<em>$id</em>", "", "up", 0L, 0L, 0L, "01:02", ""
    )

    @Test
    fun latePageCannotAppendToAnotherSearch() = runBlocking {
        val state = MutableStateFlow(SearchUiState(query = "a"))
        val release = CompletableDeferred<Unit>()
        var started = false
        val source = searchSource { keyword, page, _ ->
            if (page == 2) {
                started = true
                withContext(NonCancellable) { release.await() }
            }
            Result.success(listOf(video("$keyword$page")) to 2)
        }
        val pager = SearchPager(this, source, state, { listOf(it) }, 0)
        pager.search()
        yield()
        pager.loadMore()
        yield()
        state.value = state.value.copy(query = "b")
        pager.search()
        yield()
        release.complete(Unit)
        yield()
        assertEquals(true, started)
        assertEquals(listOf("b1"), state.value.results.map { it.bvid })
        assertEquals(1, state.value.currentPage)
        assertFalse(state.value.isLoadingMore)
    }

    @Test
    fun staleSortResponseCannotOverrideTheNewOrderForTheSameKeyword() = runBlocking {
        val state = MutableStateFlow(SearchUiState(query = "a"))
        val release = CompletableDeferred<Unit>()
        val requests = mutableListOf<String?>()
        val source = searchSource { _, _, order ->
            requests += order
            if (order.isNullOrEmpty()) withContext(NonCancellable) { release.await() }
            Result.success(listOf(video("id-$order")) to 1)
        }
        val pager = SearchPager(this, source, state, { listOf(it) }, 0)
        pager.search()
        yield()
        state.value = state.value.copy(sortBy = SearchSortOption("click", "最多播放"))
        pager.search()
        yield()
        release.complete(Unit)
        yield()
        assertEquals(listOf("", "click"), requests)
        assertEquals("id-click", state.value.results.single().bvid)
        assertFalse(state.value.isLoading)
    }

    @Test
    fun clearSuppressesEvenAFailureReturnedAfterCancellation() = runBlocking {
        val state = MutableStateFlow(SearchUiState(query = "a"))
        val release = CompletableDeferred<Unit>()
        val source = searchSource { _, _, _ ->
            withContext(NonCancellable) { release.await() }
            Result.failure(IllegalStateException("late error"))
        }
        val pager = SearchPager(this, source, state, { listOf(it) }, 0)
        pager.search()
        yield()
        pager.clear()
        release.complete(Unit)
        yield()
        assertEquals("", state.value.query)
        assertFalse(state.value.isLoading)
        assertNull(state.value.error)
    }

    @Test
    fun pagesUseSubmittedKeywordAndIgnoreRepeatedTriggersAndDuplicateIds() = runBlocking {
        val state = MutableStateFlow(SearchUiState(query = " a "))
        val requests = mutableListOf<Pair<String, Int>>()
        val source = searchSource { keyword, page, _ ->
            requests.add(keyword to page)
            Result.success(listOf(video("1"), video(""), video("$page"), video("$page")) to 2)
        }
        val pager = SearchPager(this, source, state, { listOf(it) }, 0)
        pager.search()
        yield()
        state.value = state.value.copy(query = "b")
        pager.loadMore()
        pager.loadMore()
        yield()
        assertEquals(listOf("a" to 1, "a" to 2), requests)
        assertEquals(listOf("1", "2"), state.value.results.map { it.title })
        assertEquals("b", state.value.query)
        assertFalse(state.value.hasMore)
    }
}
