package com.bilibili.pure.data.repository

import android.util.Log
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.BuildConfig
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.model.*

class CommentRepository(private val api: BilibiliApi = BilibiliApi.create()) {
    suspend fun getArticleView(cvid: Long): Result<NoteArticle> {
        return requestResult {
            val response = api.getArticleView(id = cvid)
            if (response.code == 0) {
                response.data ?: throw Exception("笔记不存在")
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getArticleView failed", it) }
    }

    suspend fun getComments(aid: Long, page: Int = 0, mode: Int = 3): Result<CommentList> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getComments: aid=$aid page=$page mode=$mode")
        return requestResult {
            val response = api.getComments(oid = aid, mode = mode, next = page)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getComments response: code=${response.code} msg=${response.message}")
            if (response.code == 0) {
                response.data ?: CommentList(null)
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getComments failed", it) }
    }

    suspend fun getReplies(aid: Long, root: Long, page: Int = 1): Result<CommentList> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getReplies: aid=$aid root=$root page=$page")
        return requestResult {
            val response = api.getReplies(oid = aid, root = root, pn = page)
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "getReplies response: code=${response.code} msg=${response.message}")
            if (response.code == 0) {
                response.data ?: CommentList(null)
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "getReplies failed", it) }
    }

    suspend fun likeComment(aid: Long, rpid: Long, like: Boolean): Result<Unit> {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "likeComment: aid=$aid rpid=$rpid like=$like")
        return requestResult {
            if (BilibiliApi.biliJct.isEmpty()) {
                throw Exception("请先登录")
            }
            val response = api.likeComment(
                oid = aid,
                rpid = rpid,
                action = if (like) 1 else 0,
                csrf = BilibiliApi.biliJct
            )
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "likeComment response: code=${response.code} msg=${response.message}")
            if (response.code == 0) {
                Unit
            } else {
                throw Exception(response.message)
            }
        }.onFailure { Log.e(BilibiliApp.TAG, "likeComment failed", it) }
    }
}
