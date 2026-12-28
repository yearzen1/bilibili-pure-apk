package com.bilibili.pure.data.api

import com.bilibili.pure.data.local.LoginSession
import com.bilibili.pure.data.model.*
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface BilibiliApi {

    @GET("x/web-interface/search/type")
    suspend fun search(
        @Query("search_type") searchType: String = "video",
        @Query("keyword") keyword: String,
        @Query("page") page: Int = 1,
        @Query("order") order: String? = null,
        @Query("duration") duration: Int? = null
    ): ApiResponse<SearchResult>

    @GET("x/web-interface/view")
    suspend fun getVideoInfo(@Query("bvid") bvid: String): ApiResponse<VideoInfo>

    @GET("x/v2/reply/main")
    suspend fun getComments(
        @Query("type") type: Int = 1,
        @Query("oid") oid: Long,
        @Query("mode") mode: Int = 3,
        @Query("ps") pageSize: Int = 20,
        @Query("next") next: Int = 0
    ): ApiResponse<CommentList>

    @GET("x/v2/reply/reply")
    suspend fun getReplies(
        @Query("type") type: Int = 1,
        @Query("oid") oid: Long,
        @Query("root") root: Long,
        @Query("ps") pageSize: Int = 20,
        @Query("pn") pn: Int = 1
    ): ApiResponse<CommentList>

    @FormUrlEncoded
    @POST("x/v2/reply/action")
    suspend fun likeComment(
        @Field("type") type: Int = 1,
        @Field("oid") oid: Long,
        @Field("rpid") rpid: Long,
        @Field("action") action: Int,
        @Field("csrf") csrf: String
    ): ApiResponse<Any>

    @FormUrlEncoded
    @POST("x/v2/history/report")
    suspend fun reportProgress(
        @retrofit2.http.Tag session: LoginSession,
        @Field("aid") aid: Long,
        @Field("cid") cid: Long,
        @Field("progress") progress: Long,
        @Field("csrf") csrf: String
    ): ApiResponse<Any>

    @GET("x/v2/history")
    suspend fun getHistory(
        @Query("pn") page: Int = 1,
        @Query("ps") pageSize: Int = 20
    ): ApiResponse<List<HistoryItem>>

    @GET("x/web-interface/history/search")
    suspend fun searchHistory(
        @Query("keyword") keyword: String,
        @Query("pn") page: Int = 1,
        @Query("business") business: String = "all"
    ): ApiResponse<HistorySearchData>

    @GET("x/space/wbi/arc/search")
    suspend fun getUserVideos(
        @Query("mid") mid: Long,
        @Query("keyword") keyword: String? = null,
        @Query("ps") pageSize: Int = 30,
        @Query("pn") page: Int = 1
    ): ApiResponse<UserSpaceData>

    @GET("x/polymer/web-space/seasons_series_list")
    suspend fun getSpaceSeasons(
        @Query("mid") mid: Long,
        @Query("page_num") pageNum: Int = 1,
        @Query("page_size") pageSize: Int = 20,
        @Query("web_location") webLocation: String = "333.1387"
    ): ApiResponse<SpaceSeasonsData>

    @GET("x/polymer/web-space/seasons_archives_list")
    suspend fun getSeasonArchives(
        @Query("mid") mid: Long,
        @Query("season_id") seasonId: Long,
        @Query("page_num") pageNum: Int = 1,
        @Query("page_size") pageSize: Int = 20,
        @Query("sort_reverse") sortReverse: Boolean? = null,
        @Query("web_location") webLocation: String = "333.1387"
    ): ApiResponse<SeasonArchiveData>

    @GET("x/player/playurl")
    suspend fun getPlayUrl(
        @Query("bvid") bvid: String,
        @Query("cid") cid: Long,
        @Query("qn") qn: Int = 80,
        @Query("fnval") fnval: Int = 1,
        @Query("fnver") fnver: Int = 0,
        @Query("fourk") fourk: Int = 1,
        @Query("platform") platform: String = "android"
    ): ApiResponse<PlayUrlInfo>

    @GET("x/player/playurl")
    suspend fun getPlayUrlDash(
        @Query("bvid") bvid: String,
        @Query("cid") cid: Long,
        @Query("qn") qn: Int = 80,
        @Query("fnval") fnval: Int = 16,
        @Query("fnver") fnver: Int = 0,
        @Query("fourk") fourk: Int = 1,
        @Query("platform") platform: String = "android"
    ): ApiResponse<PlayUrlInfo>

    @GET("x/v3/fav/folder/created/list")
    suspend fun getFavFolders(
        @Query("up_mid") upMid: Long,
        @Query("pn") page: Int = 1,
        @Query("ps") pageSize: Int = 100,
        @Query("type") type: Int? = null,
        @Query("rid") rid: Long? = null
    ): ApiResponse<FavFolderList>

    @FormUrlEncoded
    @POST("x/v3/fav/folder/add")
    suspend fun addFavFolder(
        @Field("title") title: String,
        @Field("intro") intro: String = "",
        @Field("privacy") privacy: Int = 0,
        @Field("csrf") csrf: String
    ): ApiResponse<FavFolderAddData>

    @FormUrlEncoded
    @POST("x/v3/fav/folder/edit")
    suspend fun editFavFolder(
        @Field("media_id") mediaId: Long,
        @Field("title") title: String,
        @Field("intro") intro: String = "",
        @Field("privacy") privacy: Int = 0,
        @Field("csrf") csrf: String
    ): ApiResponse<Any>

    @FormUrlEncoded
    @POST("x/v3/fav/folder/del")
    suspend fun deleteFavFolders(
        @Field("media_ids") mediaIds: String,
        @Field("platform") platform: String = "web",
        @Field("csrf") csrf: String
    ): ApiResponse<Any>

    @GET("x/v3/fav/folder/info")
    suspend fun getFavFolderInfo(
        @Query("media_id") mediaId: Long
    ): ApiResponse<FavFolderInfo?>

    @GET("x/v3/fav/resource/list")
    suspend fun getFavResources(
        @Query("media_id") mediaId: Long,
        @Query("pn") pn: Int = 1,
        @Query("ps") ps: Int = 20,
        @Query("platform") platform: String = "web",
        @Query("keyword") keyword: String? = null
    ): ApiResponse<FavResourceList>

    @GET("x/v2/fav/video/favoured")
    suspend fun getFavoured(
        @Query("aid") aid: Long
    ): ApiResponse<FavouredData>

    @FormUrlEncoded
    @POST("x/v3/fav/resource/deal")
    suspend fun dealFavResource(
        @Field("rid") rid: Long,
        @Field("type") type: Int = 2,
        @Field("add_media_ids") addMediaIds: String,
        @Field("del_media_ids") delMediaIds: String,
        @Field("csrf") csrf: String
    ): ApiResponse<Any>

    @FormUrlEncoded
    @POST("x/relation/modify")
    suspend fun modifyRelation(
        @Field("fid") fid: Long,
        @Field("act") act: Int,
        @Field("re_src") reSrc: Int = 14,
        @Field("csrf") csrf: String
    ): ApiResponse<Any>

    @GET("x/relation/followings")
    suspend fun getFollowings(
        @Query("vmid") vmid: Long,
        @Query("ps") pageSize: Int = 50,
        @Query("pn") page: Int = 1
    ): ApiResponse<FollowingListData>

    @GET("x/relation/followings/search")
    suspend fun searchFollowings(
        @Query("vmid") vmid: Long,
        @Query("name") name: String,
        @Query("pn") page: Int = 1,
        @Query("ps") pageSize: Int = 20,
        @Query("order") order: String = "desc",
        @Query("order_type") orderType: String = "attention"
    ): ApiResponse<FollowingListData>

    @GET("x/relation/stat")
    suspend fun getRelationStat(@Query("vmid") vmid: Long): ApiResponse<RelationStat>

    @GET("x/relation")
    suspend fun getRelation(@Query("fid") fid: Long): ApiResponse<RelationData>

    @GET("x/article/view")
    suspend fun getArticleView(
        @Query("id") id: Long,
        @Query("gaia_source") gaiaSource: String = "main_web",
        @Query("web_location") webLocation: String = "333.976"
    ): ApiResponse<NoteArticle>

    @GET("x/space/acc/info")
    suspend fun getSpaceAccInfo(@Query("mid") mid: Long): ApiResponse<SpaceAccInfo>

    @GET("x/web-interface/nav")
    suspend fun getNavInfo(): ApiResponse<NavInfo>

    @FormUrlEncoded
    @POST("x/internal/gaia-gateway/ExClimbWuzhi")
    suspend fun activateBuvid(
        @Field("payload") payload: String
    ): ApiResponse<Any>

    @GET("x/web-interface/card")
    suspend fun getUserCard(@Query("mid") mid: Long): ApiResponse<UserCardData>

    @GET("x/player/wbi/v2")
    suspend fun getPlayerInfo(
        @Query("aid") aid: Long,
        @Query("cid") cid: Long
    ): ApiResponse<PlayerInfo>

    @GET("x/player/videoshot")
    suspend fun getVideoShot(
        @Query("aid") aid: Long,
        @Query("cid") cid: Long,
        @Query("index") index: Int = 1
    ): ApiResponse<VideoShotRaw>

    /**
     * 拉取一段弹幕（protobuf）。
     * segment_index 从 1 开始，每段 6 分钟。
     */
    @GET("x/v2/dm/web/seg.so")
    suspend fun getDanmakuSegment(
        @Query("type") type: Int = 1,
        @Query("oid") cid: Long,
        @Query("pid") aid: Long,
        @Query("segment_index") segmentIndex: Int
    ): retrofit2.Response<okhttp3.ResponseBody>
}
