package com.bilibili.pure.domain.model

data class CommentList(
    val replies: List<CommentItem>?,
    val cursor: CommentCursor? = null,
    val topReplies: List<CommentItem>? = null
)

data class CommentItem(
    val rpid: Long,
    val content: CommentContent,
    val member: CommentMember,
    val like: Int = 0,
    val rcount: Int = 0,
    val ctime: Long = 0,
    val action: Int = 0,
    val noteCvid: Long = 0,
    val noteCvidStr: String = "",
    val replyControl: CommentReplyControl? = null
)

data class CommentReplyControl(
    val isNote: Boolean? = null,
    val isNoteV2: Boolean? = null,
    val hideNoteIcon: Boolean? = null
)

data class CommentContent(
    val message: String,
    val emote: Map<String, EmoteInfo>? = null,
    val pictures: List<CommentPicture>? = null,
    val jumpUrl: Map<String, CommentJumpUrl>? = null
)

data class CommentJumpUrl(
    val pcUrl: String = "",
    val appSchema: String = "",
    val title: String = ""
)

data class NoteArticle(
    val id: Long = 0,
    val title: String = "",
    val summary: String? = null,
    val bannerUrl: String? = null,
    val author: NoteArticleAuthor? = null,
    val content: String = "",
    val imageUrls: List<String>? = null,
    val publishTime: Long = 0,
    val stats: NoteArticleStats? = null,
    val type: Int? = null
)

data class NoteArticleAuthor(
    val mid: Long = 0,
    val name: String = "",
    val face: String = ""
)

data class NoteArticleStats(
    val view: Int = 0,
    val reply: Int = 0,
    val like: Int = 0,
    val share: Int = 0,
    val coin: Int = 0,
    val favorite: Int = 0
)

data class EmoteInfo(
    val text: String = "",
    val url: String = "",
    val meta: EmoteMeta? = null
)

data class EmoteMeta(
    val size: Int = 1
)

data class CommentPicture(
    val imgSrc: String,
    val imgWidth: Int,
    val imgHeight: Int,
    val imgSize: Double,
    val playGifThumbnail: Boolean = false
)

data class CommentMember(
    val mid: Long = 0,
    val uname: String,
    val avatar: String
)

data class CommentCursor(
    val prev: Int = 0,
    val next: Int = 0,
    val isEnd: Boolean = true
)
