package com.bilibili.pure.domain.port

import com.bilibili.pure.domain.model.*

interface SearchPort {
    suspend fun search(keyword: String, page: Int = 1, order: String? = null): Result<Pair<List<SearchVideoItem>, Int>>
}
