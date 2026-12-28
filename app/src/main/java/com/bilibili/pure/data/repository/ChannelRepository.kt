package com.bilibili.pure.data.repository

import android.util.Log
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.BuildConfig
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.model.*

class ChannelRepository(private val api: BilibiliApi = BilibiliApi.create()) {
    suspend fun getUserVideos(mid: Long, page: Int = 1): Result<Pair<List<UserVideoItem>, UserSpacePage?>> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getUserVideos: mid=$mid page=$page")
        return requestResult<Pair<List<UserVideoItem>, UserSpacePage?>> {
            val response = api.getUserVideos(mid = mid, page = page)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getUserVideos response: code=${response.code} msg=${response.message}")
            if (response.code == 0) {
                val data = response.data
                Pair(data?.list?.vlist ?: emptyList(), data?.page)
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getUserVideos failed", it) }
    }

    suspend fun searchChannelVideos(mid: Long, keyword: String, page: Int = 1): Result<Pair<List<UserVideoItem>, UserSpacePage?>> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "searchChannelVideos: mid=$mid keyword=$keyword page=$page")
        return requestResult<Pair<List<UserVideoItem>, UserSpacePage?>> {
            val response = api.getUserVideos(mid = mid, keyword = keyword, page = page)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "searchChannelVideos response: code=${response.code} msg=${response.message}")
            if (response.code == 0) {
                val data = response.data
                Pair(data?.list?.vlist ?: emptyList(), data?.page)
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "searchChannelVideos failed", it) }
    }

    suspend fun getSpaceSeasons(mid: Long, pageNum: Int = 1): Result<SpaceSeasonsData> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSpaceSeasons: mid=$mid pageNum=$pageNum")
        return requestResult {
            val response = api.getSpaceSeasons(mid = mid, pageNum = pageNum)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSpaceSeasons response: code=${response.code} msg=${response.message}")
            if (response.code == 0) response.data ?: throw Exception("No data")
            else throw Exception(response.message)
        }.onFailure { Log.e(BilibiliApp.TAG, "getSpaceSeasons failed", it) }
    }

    suspend fun getSeasonArchives(mid: Long, seasonId: Long, pageNum: Int = 1, sortReverse: Boolean? = null): Result<SeasonArchiveData> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSeasonArchives: mid=$mid seasonId=$seasonId pageNum=$pageNum sortReverse=$sortReverse")
        return requestResult {
            val response = api.getSeasonArchives(mid = mid, seasonId = seasonId, pageNum = pageNum, sortReverse = sortReverse)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSeasonArchives response: code=${response.code} msg=${response.message}")
            if (response.code == 0) response.data ?: throw Exception("No data")
            else throw Exception(response.message)
        }.onFailure { Log.e(BilibiliApp.TAG, "getSeasonArchives failed", it) }
    }

    // 合集视频列表：使用 seasons_archives_list API（已验证无需 WBI 签名，Safari UA 可通过）
    suspend fun getSeasonArchivesViaView(bvid: String): Result<Pair<List<SeasonArchiveItem>, SeasonMeta?>> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSeasonArchivesViaView: bvid=$bvid")
        return requestResult {
            val response = api.getVideoInfo(bvid)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSeasonArchivesViaView response: code=${response.code} msg=${response.message}")
            if (response.code != 0) throw Exception(response.message)
            val ugc = response.data?.ugcSeason ?: throw Exception("该视频不属于合集")
            val episodes = ugc.sections?.flatMap { it.episodes ?: emptyList() } ?: emptyList()
            val items = episodes.map { ep ->
                SeasonArchiveItem(
                    bvid = ep.bvid,
                    title = ep.arc?.title ?: ep.title,
                    pic = ep.arc?.pic ?: "",
                    duration = ep.arc?.duration ?: ep.page?.duration ?: 0,
                    pubdate = ep.arc?.pubdate ?: 0,
                    stat = ep.arc?.stat
                )
            }
            val meta = SeasonMeta(
                seasonId = ugc.id,
                name = ugc.title,
                cover = ugc.cover,
                total = items.size,
                description = ugc.intro
            )
            items to meta
        }.onFailure { Log.e(BilibiliApp.TAG, "getSeasonArchivesViaView failed", it) }
    }

    suspend fun modifyRelation(fid: Long, act: Int): Result<Unit> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "modifyRelation: fid=$fid act=$act")
        return requestResult {
            val response = api.modifyRelation(fid = fid, act = act, csrf = BilibiliApi.biliJct)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "modifyRelation response: code=${response.code} msg=${response.message}")
            if (response.code != 0) throw Exception(response.message)
        }.onFailure { Log.e(BilibiliApp.TAG, "modifyRelation failed", it) }
    }

    suspend fun getFollowings(vmid: Long, page: Int = 1): Result<Pair<List<FollowingItem>, Int>> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getFollowings: vmid=$vmid page=$page")
        return requestResult<Pair<List<FollowingItem>, Int>> {
            val response = api.getFollowings(vmid = vmid, page = page)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getFollowings response: code=${response.code}")
            if (response.code == 0) {
                val data = response.data
                Pair(data?.list ?: emptyList(), data?.total ?: 0)
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getFollowings failed", it) }
    }

    suspend fun searchFollowings(vmid: Long, name: String, page: Int = 1): Result<Pair<List<FollowingItem>, Int>> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "searchFollowings: vmid=$vmid name=$name page=$page")
        return requestResult<Pair<List<FollowingItem>, Int>> {
            val response = api.searchFollowings(vmid = vmid, name = name, page = page)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "searchFollowings response: code=${response.code}")
            if (response.code == 0) {
                val data = response.data
                Pair(data?.list ?: emptyList(), data?.total ?: 0)
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "searchFollowings failed", it) }
    }

    suspend fun getRelationStat(vmid: Long): Result<RelationStat> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getRelationStat: vmid=$vmid")
        return requestResult {
            val response = api.getRelationStat(vmid = vmid)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getRelationStat response: code=${response.code}")
            if (response.code == 0) {
                response.data ?: throw Exception("Empty stat")
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getRelationStat failed", it) }
    }

    suspend fun getSpaceAccInfo(mid: Long): Result<SpaceAccInfo> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSpaceAccInfo: mid=$mid")
        return requestResult {
            val response = api.getSpaceAccInfo(mid = mid)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getSpaceAccInfo response: code=${response.code}")
            if (response.code == 0) {
                response.data ?: throw Exception("Empty space info")
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getSpaceAccInfo failed", it) }
    }

    suspend fun getNavInfo(): Result<NavInfo> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getNavInfo")
        return requestResult {
            val response = api.getNavInfo()
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getNavInfo response: code=${response.code} face=${response.data?.face}")
            if (response.code == 0) {
                response.data ?: throw Exception("Empty nav info")
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getNavInfo failed", it) }
    }

    suspend fun getUserCard(mid: Long): Result<UserCardData> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getUserCard: mid=$mid")
        return requestResult {
            val response = api.getUserCard(mid = mid)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getUserCard response: code=${response.code} face=${response.data?.card?.face}")
            if (response.code == 0) {
                response.data ?: throw Exception("Empty user card")
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getUserCard failed", it) }
    }

    suspend fun checkRelation(fid: Long): Result<Boolean> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "checkRelation: fid=$fid")
        return try {
            val response = api.getRelation(fid)
            if (response.code != 0) {
                Result.failure(Exception("getRelation failed: code=${response.code} msg=${response.message}"))
            } else {
                val attr = response.data?.attribute ?: 0
                Result.success(attr == 2 || attr == 6)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(BilibiliApp.TAG, "checkRelation failed", e)
            Result.failure(e)
        }
    }
}
