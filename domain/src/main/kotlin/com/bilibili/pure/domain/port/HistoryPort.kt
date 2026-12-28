package com.bilibili.pure.domain.port

import com.bilibili.pure.domain.model.*

interface HistoryPort {
    suspend fun getHistory(page: Int = 1, pageSize: Int = 20): Result<List<HistoryItem>>
    suspend fun searchHistory(keyword: String, page: Int = 1): Result<List<HistorySearchItem>>
}
