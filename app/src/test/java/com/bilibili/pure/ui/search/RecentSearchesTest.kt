package com.bilibili.pure.ui.search

import com.bilibili.pure.domain.search.RecentSearches
import com.bilibili.pure.domain.search.SearchHistoryPort
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentSearchesTest {
    private val store = object : SearchHistoryPort {
        var items = emptyList<String>()
        override fun load() = items
        override fun save(history: List<String>) { items = history }
        override fun clear() { items = emptyList() }
    }

    @Test fun recentQueriesStayUniqueAndKeepOnlyTen() {
        val recent = RecentSearches(store)
        (0..10).forEach { recent.add(it.toString()) }
        assertEquals((10 downTo 1).map { it.toString() }, store.items)
        assertEquals(listOf("2", "10"), recent.add("2").take(2))
        assertEquals(10, recent.load().size)
        assertEquals(9, recent.remove("2").size)
        recent.clear()
        assertEquals(emptyList<String>(), store.items)
    }
}
