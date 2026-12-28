package com.bilibili.pure.data.model

internal fun CommentList.toDomain() = com.bilibili.pure.domain.model.CommentList(
    replies = replies?.map { it.toDomain() },
    cursor = cursor?.toDomain(),
    topReplies = topReplies?.map { it.toDomain() }
)

internal fun CommentItem.toDomain() = com.bilibili.pure.domain.model.CommentItem(
    rpid = rpid,
    content = content?.toDomain() ?: com.bilibili.pure.domain.model.CommentContent(""),
    member = member?.toDomain() ?: com.bilibili.pure.domain.model.CommentMember(uname = "", avatar = ""),
    like = like,
    rcount = rcount,
    ctime = ctime,
    action = action,
    noteCvid = noteCvid,
    noteCvidStr = noteCvidStr.orEmpty(),
    replyControl = replyControl?.toDomain()
)

internal fun CommentReplyControl.toDomain() = com.bilibili.pure.domain.model.CommentReplyControl(
    isNote = isNote,
    isNoteV2 = isNoteV2,
    hideNoteIcon = hideNoteIcon
)

internal fun CommentContent.toDomain() = com.bilibili.pure.domain.model.CommentContent(
    message = message.orEmpty(),
    emote = emote?.mapValues { it.value.toDomain() },
    pictures = pictures?.map { it.toDomain() },
    jumpUrl = jumpUrl?.mapValues { it.value.toDomain() }
)

internal fun CommentJumpUrl.toDomain() = com.bilibili.pure.domain.model.CommentJumpUrl(
    pcUrl = pcUrl.orEmpty(),
    appSchema = appSchema.orEmpty(),
    title = title.orEmpty()
)

internal fun NoteArticle.toDomain() = com.bilibili.pure.domain.model.NoteArticle(
    id = id,
    title = title.orEmpty(),
    summary = summary,
    bannerUrl = bannerUrl,
    author = author?.toDomain(),
    content = content.orEmpty(),
    imageUrls = imageUrls,
    publishTime = publishTime,
    stats = stats?.toDomain(),
    type = type
)

internal fun NoteArticleAuthor.toDomain() = com.bilibili.pure.domain.model.NoteArticleAuthor(
    mid = mid,
    name = name.orEmpty(),
    face = face.orEmpty()
)

internal fun NoteArticleStats.toDomain() = com.bilibili.pure.domain.model.NoteArticleStats(
    view = view,
    reply = reply,
    like = like,
    share = share,
    coin = coin,
    favorite = favorite
)

internal fun EmoteInfo.toDomain() = com.bilibili.pure.domain.model.EmoteInfo(
    text = text.orEmpty(),
    url = url.orEmpty(),
    meta = meta?.toDomain()
)

internal fun EmoteMeta.toDomain() = com.bilibili.pure.domain.model.EmoteMeta(
    size = size
)

internal fun CommentPicture.toDomain() = com.bilibili.pure.domain.model.CommentPicture(
    imgSrc = imgSrc.orEmpty(),
    imgWidth = imgWidth,
    imgHeight = imgHeight,
    imgSize = imgSize,
    playGifThumbnail = playGifThumbnail
)

internal fun CommentMember.toDomain() = com.bilibili.pure.domain.model.CommentMember(
    mid = mid,
    uname = uname.orEmpty(),
    avatar = avatar.orEmpty()
)

internal fun CommentCursor.toDomain() = com.bilibili.pure.domain.model.CommentCursor(
    prev = prev,
    next = next,
    isEnd = isEnd
)
