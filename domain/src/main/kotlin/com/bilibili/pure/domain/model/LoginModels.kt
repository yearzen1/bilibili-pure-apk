package com.bilibili.pure.domain.model

data class QRLoginData(
    val url: String,
    val qrcodeKey: String
)

data class QRPollData(
    val url: String? = null,
    val refreshToken: String? = null,
    val timestamp: Long = 0,
    val code: Int? = null,
    val message: String? = null
)

data class CaptchaData(
    val type: String = "",
    val token: String = "",
    val geetest: GeetestData? = null
)

data class GeetestData(
    val gt: String = "",
    val challenge: String = ""
)

data class SmsSendData(
    val captchaKey: String = ""
)

data class WebKeyData(
    val hash: String = "",
    val key: String = ""
)
