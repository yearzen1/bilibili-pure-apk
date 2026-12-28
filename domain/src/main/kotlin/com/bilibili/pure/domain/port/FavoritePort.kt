package com.bilibili.pure.domain.port

import com.bilibili.pure.domain.model.*

interface FavoritePort {
    suspend fun getFavFolders(upMid: Long, rid: Long? = null): Result<List<FavFolder>>
    suspend fun addFavFolder(title: String, intro: String = "", privacy: Int = 0): Result<Long>
    suspend fun editFavFolder(mediaId: Long, title: String, intro: String, privacy: Int): Result<Unit>
    suspend fun deleteFavFolders(mediaIds: List<Long>): Result<Unit>
    suspend fun getFavFolderInfo(mediaId: Long): Result<FavFolderInfo>
    suspend fun getFavResources(mediaId: Long, page: Int = 1, keyword: String? = null): Result<Pair<List<FavResourceItem>, Boolean>>
    suspend fun checkFavoured(aid: Long): Result<Boolean>
    suspend fun dealFavResource(rid: Long, addMediaIds: String, delMediaIds: String): Result<Unit>
}
