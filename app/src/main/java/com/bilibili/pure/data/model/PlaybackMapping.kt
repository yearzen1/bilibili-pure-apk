package com.bilibili.pure.data.model

internal fun PlayUrlInfo.toDomain() = com.bilibili.pure.domain.model.PlayUrlInfo(
    quality = quality,
    format = format.orEmpty(),
    timelength = timelength,
    accept_quality = accept_quality,
    accept_description = accept_description,
    durl = durl?.map { it.toDomain() },
    dash = dash?.toDomain()
)

internal fun DurlItem.toDomain() = com.bilibili.pure.domain.model.DurlItem(
    url = url.orEmpty(),
    length = length,
    size = size
)

internal fun DashData.toDomain() = com.bilibili.pure.domain.model.DashData(
    duration = duration,
    minBufferTime = minBufferTime,
    video = video?.map { it.toDomain() },
    audio = audio?.map { it.toDomain() },
    dolby = dolby?.toDomain(),
    flac = flac?.toDomain()
)

internal fun DashStream.toDomain() = com.bilibili.pure.domain.model.DashStream(
    id = id,
    baseUrl = baseUrl.orEmpty(),
    base_url = base_url.orEmpty(),
    backupUrl = backupUrl,
    backup_url = backup_url,
    bandwidth = bandwidth,
    mimeType = mimeType.orEmpty(),
    mime_type = mime_type.orEmpty(),
    codecs = codecs.orEmpty(),
    width = width,
    height = height,
    frameRate = frameRate.orEmpty(),
    frame_rate = frame_rate.orEmpty(),
    codecid = codecid
)

internal fun DashDolby.toDomain() = com.bilibili.pure.domain.model.DashDolby(
    type = type,
    audio = audio?.map { it.toDomain() }
)

internal fun DashFlac.toDomain() = com.bilibili.pure.domain.model.DashFlac(
    display = display,
    audio = audio?.toDomain()
)
