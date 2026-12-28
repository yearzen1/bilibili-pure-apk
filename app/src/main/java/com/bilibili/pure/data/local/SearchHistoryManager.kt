package com.bilibili.pure.data.local

import android.content.SharedPreferences
import com.bilibili.pure.domain.search.SearchHistoryPort
import org.json.JSONException
import org.json.JSONArray

class SearchHistoryManager(private val prefs: SharedPreferences) : SearchHistoryPort {

    companion object {
        private const val KEY = "search_history"
    }

    override fun load(): List<String> {
        val json = prefs.getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (e: JSONException) {
            emptyList()
        }
    }

    override fun save(history: List<String>) {
        val arr = JSONArray(history)
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    override fun clear() {
        prefs.edit().remove(KEY).apply()
    }
}
