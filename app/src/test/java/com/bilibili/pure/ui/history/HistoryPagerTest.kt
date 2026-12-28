package com.bilibili.pure.ui.history

import com.bilibili.pure.data.model.HistoryItem
import com.bilibili.pure.data.model.VideoOwner
import com.bilibili.pure.data.model.VideoStat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HistoryPagerTest {
    private fun item(id: String) = HistoryItem(
        bvid = id, aid = 1L, title = id, owner = VideoOwner(1, "", ""),
        stat = VideoStat(), duration = 0, progress = 0, viewAt = 0
    )

    @Test
    fun searchPagesDoNotAdvanceNormalHistory() = runBlocking {
        val requests = mutableListOf<Pair<String, Int>>()
        val pager = HistoryPager(this, 0) { keyword, page ->
            requests.add(keyword to page)
            if (keyword.isEmpty()) Result.success(List(20) { item("normal-$page-$it") })
            else Result.success(listOf(item("match")))
        }
        pager.loadHistory()
        yield()
        pager.setSearchQuery("match")
        yield()
        pager.loadMore()
        yield()
        assertFalse(pager.uiState.value.hasMore)
        assertEquals(1, pager.uiState.value.items.size)
        pager.setSearchQuery("")
        pager.loadMore()
        yield()
        assertEquals(40, pager.uiState.value.items.size)
        assertEquals(listOf("" to 1, "match" to 1, "match" to 2, "" to 2), requests)
    }

    @Test
    fun clearingSearchDuringInitialLoadRestartsNormalHistory() = runBlocking {
        val requests = mutableListOf<String>()
        val pager = HistoryPager(this, 0) { keyword, _ ->
            requests.add(keyword)
            if (requests.size == 1 || keyword.isNotEmpty()) kotlinx.coroutines.awaitCancellation()
            Result.success(listOf(item("normal")))
        }
        pager.loadHistory()
        yield()
        pager.setSearchQuery("a")
        yield()
        pager.setSearchQuery("")
        yield()
        assertEquals(listOf("", "a", ""), requests)
        assertEquals("", pager.uiState.value.searchQuery)
        assertFalse(pager.uiState.value.isLoading)
        assertEquals("normal", pager.uiState.value.items.single().bvid)
    }

    @Test
    fun lateResultCannotReplaceNewKeyword() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val pager = HistoryPager(this, 0) { keyword, _ ->
            if (keyword == "a") withContext(NonCancellable) { release.await() }
            Result.success(listOf(item(keyword)))
        }
        pager.setSearchQuery("a")
        yield()
        pager.setSearchQuery("ab")
        yield()
        release.complete(Unit)
        yield()
        assertEquals("ab", pager.uiState.value.items.single().bvid)
        assertFalse(pager.uiState.value.isLoading)
    }
}
