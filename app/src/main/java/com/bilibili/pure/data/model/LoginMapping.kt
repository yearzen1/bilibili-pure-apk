package com.bilibili.pure.data.model

internal fun QRLoginData.toDomain(): com.bilibili.pure.domain.model.QRLoginData {
    require(!url.isNullOrBlank() && !qrcodeKey.isNullOrBlank()) { "二维码信息不完整，请重试" }
    return com.bilibili.pure.domain.model.QRLoginData(url, qrcodeKey)
}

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
