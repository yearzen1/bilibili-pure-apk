package com.bilibili.pure.domain.port

import com.bilibili.pure.domain.model.*

interface AuthPort {
    suspend fun generateQRCode(): Result<QRLoginData>
    suspend fun pollQRCode(key: String): Result<Pair<Int, QRPollData?>>
    suspend fun getCaptcha(): Result<CaptchaData>
    suspend fun sendSmsCode(tel: String, token: String, challenge: String, validate: String, seccode: String): Result<SmsSendData>
    suspend fun smsLoginRaw(tel: String, code: String, captchaKey: String): Result<Map<String, String>>
    suspend fun getWebKey(): Result<WebKeyData>
    suspend fun passwordLoginRaw(username: String, password: String, token: String, challenge: String, validate: String, seccode: String): Result<Map<String, String>>
}
