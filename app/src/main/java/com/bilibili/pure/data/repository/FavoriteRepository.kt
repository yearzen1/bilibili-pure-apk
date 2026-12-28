package com.bilibili.pure.data.repository

import android.util.Log
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.BuildConfig
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.domain.requestResult
import com.bilibili.pure.data.model.toDomain
import com.bilibili.pure.domain.model.*
import com.bilibili.pure.domain.port.FavoritePort

class FavoriteRepository(
    private val api: BilibiliApi,
    private val csrf: () -> String
) : FavoritePort {
    override suspend fun getFavFolders(upMid: Long, rid: Long?): Result<List<FavFolder>> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getFavFolders: upMid=$upMid rid=$rid")
        return requestResult {
            val all = mutableListOf<FavFolder>()
            var page = 1
            while (true) {
                val response = api.getFavFolders(
                    upMid = upMid,
                    page = page,
                    pageSize = 100,
                    type = if (rid != null) 2 else null,
                    rid = rid
                )
                if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getFavFolders page=$page code=${response.code}")
                if (response.code != 0) throw Exception(response.message)
                val items = response.data?.list?.map { it.toDomain() } ?: emptyList()
                val total = response.data?.count ?: 0
                all += items
                page++
                if (items.isEmpty() || all.size >= total || page > 50) break
            }
            all
        }.onFailure { Log.e(BilibiliApp.TAG, "getFavFolders failed", it) }
    }

    override suspend fun addFavFolder(title: String, intro: String, privacy: Int): Result<Long> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "addFavFolder: title=$title privacy=$privacy")
        return requestResult {
            if (csrf().isEmpty()) throw Exception("未登录")
            val response = api.addFavFolder(
                title = title,
                intro = intro,
                privacy = privacy,
                csrf = csrf()
            )
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "addFavFolder response: code=${response.code} msg=${response.message}")
            if (response.code == 0) {
                val id = response.data?.folderId()
                if (id == null || id == 0L) throw Exception("创建收藏夹失败")
                id
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "addFavFolder failed", it) }
    }

    override suspend fun editFavFolder(mediaId: Long, title: String, intro: String, privacy: Int): Result<Unit> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "editFavFolder: id=$mediaId title=$title privacy=$privacy")
        return requestResult {
            if (csrf().isEmpty()) throw Exception("未登录")
            val response = api.editFavFolder(
                mediaId = mediaId,
                title = title,
                intro = intro,
                privacy = privacy,
                csrf = csrf()
            )
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "editFavFolder response: code=${response.code} msg=${response.message}")
            if (response.code != 0) throw Exception(response.message)
        }.onFailure { Log.e(BilibiliApp.TAG, "editFavFolder failed", it) }
    }

    override suspend fun deleteFavFolders(mediaIds: List<Long>): Result<Unit> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "deleteFavFolders: ids=$mediaIds")
        return requestResult {
            if (mediaIds.isEmpty()) throw Exception("请选择要删除的收藏夹")
            if (csrf().isEmpty()) throw Exception("未登录")
            val response = api.deleteFavFolders(
                mediaIds = mediaIds.joinToString(","),
                csrf = csrf()
            )
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "deleteFavFolders response: code=${response.code} msg=${response.message}")
            if (response.code != 0) throw Exception(response.message)
        }.onFailure { Log.e(BilibiliApp.TAG, "deleteFavFolders failed", it) }
    }

    override suspend fun getFavFolderInfo(mediaId: Long): Result<FavFolderInfo> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getFavFolderInfo: id=$mediaId")
        return requestResult {
            val response = api.getFavFolderInfo(mediaId = mediaId)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getFavFolderInfo response: code=${response.code} msg=${response.message}")
            if (response.code == 0) {
                response.data?.toDomain() ?: throw Exception("收藏夹信息为空")
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getFavFolderInfo failed", it) }
    }

    override suspend fun getFavResources(mediaId: Long, page: Int, keyword: String?): Result<Pair<List<FavResourceItem>, Boolean>> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getFavResources: mediaId=$mediaId page=$page keyword=$keyword")
        return requestResult<Pair<List<FavResourceItem>, Boolean>> {
            val response = api.getFavResources(mediaId = mediaId, pn = page, keyword = keyword)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getFavResources response: code=${response.code} msg=${response.message}")
            if (response.code == 0) {
                val data = response.data
                Pair(data?.medias?.map { it.toDomain() } ?: emptyList(), data?.hasMore ?: false)
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getFavResources failed", it) }
    }

    override suspend fun checkFavoured(aid: Long): Result<Boolean> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "checkFavoured: aid=$aid")
        return requestResult {
            val response = api.getFavoured(aid = aid)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "checkFavoured response: code=${response.code} msg=${response.message}")
            if (response.code == 0) {
                response.data?.favoured ?: false
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "checkFavoured failed", it) }
    }

    override suspend fun dealFavResource(rid: Long, addMediaIds: String, delMediaIds: String): Result<Unit> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "dealFavResource: rid=$rid add=$addMediaIds del=$delMediaIds")
        return requestResult {
            val response = api.dealFavResource(
                rid = rid,
                addMediaIds = addMediaIds,
                delMediaIds = delMediaIds,
                csrf = csrf()
            )
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "dealFavResource response: code=${response.code} msg=${response.message}")
            if (response.code != 0) {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "dealFavResource failed", it) }
    }
}
