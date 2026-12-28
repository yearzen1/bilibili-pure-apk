package com.bilibili.pure.data.model

internal fun QRLoginData.toDomain() = com.bilibili.pure.domain.model.QRLoginData(
    url = url.orEmpty(),
    qrcodeKey = qrcodeKey.orEmpty()
)

internal fun QRPollData.toDomain() = com.bilibili.pure.domain.model.QRPollData(
    url = url,
    refreshToken = refreshToken,
    timestamp = timestamp,
    code = code,
    message = message
)

internal fun CaptchaData.toDomain() = com.bilibili.pure.domain.model.CaptchaData(
    type = type.orEmpty(),
    token = token.orEmpty(),
    geetest = geetest?.toDomain()
)

internal fun GeetestData.toDomain() = com.bilibili.pure.domain.model.GeetestData(
    gt = gt.orEmpty(),
    challenge = challenge.orEmpty()
)

internal fun SmsSendData.toDomain() = com.bilibili.pure.domain.model.SmsSendData(
    captchaKey = captchaKey.orEmpty()
)

internal fun WebKeyData.toDomain() = com.bilibili.pure.domain.model.WebKeyData(
    hash = hash.orEmpty(),
    key = key.orEmpty()
)
