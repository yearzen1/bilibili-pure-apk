package com.bilibili.pure.domain.port

import com.bilibili.pure.domain.model.*

interface ChannelPort {
    suspend fun getUserVideos(mid: Long, page: Int = 1): Result<Pair<List<UserVideoItem>, UserSpacePage?>>
    suspend fun searchChannelVideos(mid: Long, keyword: String, page: Int = 1): Result<Pair<List<UserVideoItem>, UserSpacePage?>>
    suspend fun getSpaceSeasons(mid: Long, pageNum: Int = 1): Result<SpaceSeasonsData>
    suspend fun getSeasonArchives(mid: Long, seasonId: Long, pageNum: Int = 1, sortReverse: Boolean? = null): Result<SeasonArchiveData>
    suspend fun getSeasonArchivesViaView(bvid: String): Result<Pair<List<SeasonArchiveItem>, SeasonMeta?>>
    suspend fun modifyRelation(fid: Long, act: Int): Result<Unit>
    suspend fun getFollowings(vmid: Long, page: Int = 1): Result<Pair<List<FollowingItem>, Int>>
    suspend fun searchFollowings(vmid: Long, name: String, page: Int = 1): Result<Pair<List<FollowingItem>, Int>>
    suspend fun getRelationStat(vmid: Long): Result<RelationStat>
    suspend fun getSpaceAccInfo(mid: Long): Result<SpaceAccInfo>
    suspend fun getNavInfo(): Result<NavInfo>
    suspend fun getUserCard(mid: Long): Result<UserCardData>
    suspend fun checkRelation(fid: Long): Result<Boolean>
}
