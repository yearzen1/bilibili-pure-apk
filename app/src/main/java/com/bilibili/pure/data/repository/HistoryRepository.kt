package com.bilibili.pure.data.repository

import android.util.Log
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.BuildConfig
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.local.LoginSession
import com.bilibili.pure.data.model.*

class HistoryRepository(private val api: BilibiliApi = BilibiliApi.create()) {
    suspend fun getHistory(page: Int = 1, pageSize: Int = 20): Result<List<HistoryItem>> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getHistory: page=$page pageSize=$pageSize")
        return requestResult {
            val response = api.getHistory(page = page, pageSize = pageSize)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getHistory response: code=${response.code}")
            if (response.code == 0) {
                response.data ?: emptyList()
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getHistory failed", it) }
    }

    suspend fun searchHistory(keyword: String, page: Int = 1): Result<List<HistorySearchItem>> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "searchHistory: keyword=$keyword page=$page")
        return requestResult {
            val response = api.searchHistory(keyword = keyword, page = page)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "searchHistory response: code=${response.code}")
            if (response.code == 0) {
                response.data?.list ?: emptyList()
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "searchHistory failed", it) }
    }

    suspend fun reportProgress(session: LoginSession, aid: Long, cid: Long, progress: Long): Result<Unit> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "reportProgress: aid=$aid cid=$cid progress=${progress}s")
        return requestResult<Unit> {
            val response = api.reportProgress(aid = aid, cid = cid, progress = progress, csrf = session.csrf, session = session)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "reportProgress response: code=${response.code} msg=${response.message}")
            if (response.code != 0) {
                Log.w(BilibiliApp.TAG, "reportProgress failed: code=${response.code} msg=${response.message}")
                throw IllegalStateException("history/report code=${response.code} msg=${response.message}")
            }
            Log.d(BilibiliApp.TAG, "reportProgress ok: aid=$aid cid=$cid progress=${progress}s")
        }.onFailure { Log.e(BilibiliApp.TAG, "reportProgress exception: aid=$aid cid=$cid", it) }
    }
}
