package com.bilibili.pure.data.model

internal fun SubtitleBody.toDomain() = com.bilibili.pure.domain.model.SubtitleBody(
    font_size = font_size,
    font_color = font_color.orEmpty(),
    body = body.map { it.toDomain() }
)

internal fun SubtitleCue.toDomain() = com.bilibili.pure.domain.model.SubtitleCue(
    from = from,
    to = to,
    content = content.orEmpty(),
    sid = sid,
    location = location
)
