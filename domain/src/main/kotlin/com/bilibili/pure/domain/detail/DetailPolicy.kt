package com.bilibili.pure.domain.detail

import com.bilibili.pure.domain.model.CommentCursor
import com.bilibili.pure.domain.model.CommentItem
import com.bilibili.pure.domain.model.FavFolder

fun appendUniqueComments(
    existing: List<CommentItem>,
    incoming: List<CommentItem>
): List<CommentItem> = (existing + incoming).distinctBy { it.rpid }

data class CommentPageState(
    val nextCursor: Int,
    val hasMore: Boolean,
    val loading: Boolean = false,
    val retryRequired: Boolean = false
) {
    fun begin(manual: Boolean): CommentPageState? {
        if (loading || !hasMore || (retryRequired && !manual)) return null
        return copy(loading = true, retryRequired = false)
    }

    fun failed(): CommentPageState = copy(loading = false, retryRequired = true)
}

fun resolveCommentPage(
    cursor: CommentCursor?,
    requestedCursor: Int
): CommentPageState {
    val nextCursor = cursor?.next ?: 0
    return CommentPageState(
        nextCursor = nextCursor,
        hasMore = cursor != null && !cursor.isEnd && nextCursor > requestedCursor
    )
}

fun isCurrentCommentRequest(
    requestGeneration: Long,
    currentGeneration: Long
): Boolean = requestGeneration == currentGeneration

data class FavDealParams(
    val addMediaIds: String,
    val delMediaIds: String
)

fun pickDefaultFolderId(folders: List<FavFolder>): Long? {
    if (folders.isEmpty()) return null
    val default = folders.firstOrNull { (it.attr and 0b10) == 0 }
    return (default ?: folders.first()).id
}

fun favDealParams(favor: Boolean, folderIds: List<Long>): FavDealParams? {
    if (folderIds.isEmpty()) return null
    val ids = folderIds.joinToString(",")
    return if (favor) {
        FavDealParams(addMediaIds = ids, delMediaIds = "")
    } else {
        FavDealParams(addMediaIds = "", delMediaIds = ids)
    }
}

fun favouredFolderIds(folders: List<FavFolder>): List<Long> =
    folders.filter { it.favState != 0 }.map { it.id }
