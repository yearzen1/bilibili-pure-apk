package com.bilibili.pure.domain.port

import com.bilibili.pure.domain.model.*

interface CommentPort {
    suspend fun getArticleView(cvid: Long): Result<NoteArticle>
    suspend fun getComments(aid: Long, page: Int = 0, mode: Int = 3): Result<CommentList>
    suspend fun getReplies(aid: Long, root: Long, page: Int = 1): Result<CommentList>
    suspend fun likeComment(aid: Long, rpid: Long, like: Boolean): Result<Unit>
}
