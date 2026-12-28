package com.bilibili.pure.domain.search

interface SearchHistoryPort {
    fun load(): List<String>
    fun save(history: List<String>)
    fun clear()
}

class RecentSearches(private val store: SearchHistoryPort) {
    fun load() = store.load()

    fun add(query: String): List<String> =
        (listOf(query) + load()).distinct().take(10).also(store::save)

    fun remove(query: String): List<String> =
        load().filterNot { it == query }.also(store::save)

    fun clear(): List<String> {
        store.clear()
        return emptyList()
    }
}
