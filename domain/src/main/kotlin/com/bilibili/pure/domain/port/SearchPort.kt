package com.bilibili.pure.domain.port

import com.bilibili.pure.domain.model.*

interface SearchPort {
    suspend fun search(keyword: String, page: Int = 1, order: String? = null, duration: Int = 0): Result<Pair<List<SearchVideoItem>, Int>>
}
