package com.bilibili.pure.data.repository

import com.bilibili.pure.data.api.PassportApi
import com.bilibili.pure.domain.requestResult
import com.bilibili.pure.data.model.toDomain
import com.bilibili.pure.domain.model.*
import com.bilibili.pure.domain.port.AuthPort
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

class AuthRepository(
    private val passportApi: PassportApi,
    private val client: okhttp3.Call.Factory
) : AuthPort {
    override suspend fun generateQRCode(): Result<QRLoginData> {
        return requestResult {
            val response = passportApi.generateQRCode()
            if (response.code == 0) {
                response.data?.toDomain() ?: throw Exception("Empty QR code data")
            } else {
                throw Exception(response.message)
            }
        }
    }

    override suspend fun pollQRCode(key: String): Result<Pair<Int, QRPollData?>> {
        return requestResult {
            val response = passportApi.pollQRCode(key)
            val statusCode = response.data?.code ?: -1
            Pair(statusCode, response.data?.toDomain())
        }
    }

    override suspend fun getCaptcha(): Result<CaptchaData> {
        return requestResult {
            val response = passportApi.getCaptcha()
            if (response.code == 0) response.data?.toDomain() ?: throw Exception("Empty captcha")
            else throw Exception(response.message)
        }
    }

    override suspend fun sendSmsCode(tel: String, token: String, challenge: String, validate: String, seccode: String): Result<SmsSendData> {
        return requestResult {
            val response = passportApi.sendSmsCode(tel = tel, token = token, challenge = challenge, validate = validate, seccode = seccode)
            if (response.code == 0) response.data?.toDomain() ?: throw Exception("Failed to send SMS")
            else throw Exception(response.message)
        }
    }

    override suspend fun smsLoginRaw(tel: String, code: String, captchaKey: String): Result<Map<String, String>> {
        return requestResult {
            val formBody = okhttp3.FormBody.Builder()
                .add("cid", "86")
                .add("tel", tel)
                .add("code", code)
                .add("source", "main_web")
                .add("captcha_key", captchaKey)
                .add("go_url", "https://www.bilibili.com")
                .add("keep", "1")
                .build()
            val request = okhttp3.Request.Builder()
                .url("https://passport.bilibili.com/x/passport-login/web/login/sms")
                .post(formBody)
                .build()
            submit(request)
        }
    }

    override suspend fun getWebKey(): Result<WebKeyData> {
        return requestResult {
            val response = passportApi.getWebKey()
            if (response.code == 0) response.data?.toDomain() ?: throw Exception("Empty key")
            else throw Exception(response.message)
        }
    }

    override suspend fun passwordLoginRaw(username: String, password: String, token: String, challenge: String, validate: String, seccode: String): Result<Map<String, String>> {
        return requestResult {
            val formBody = okhttp3.FormBody.Builder()
                .add("username", username)
                .add("password", password)
                .add("keep", "0")
                .add("token", token)
                .add("challenge", challenge)
                .add("validate", validate)
                .add("seccode", seccode)
                .add("go_url", "https://www.bilibili.com")
                .add("source", "main_web")
                .build()
            val request = okhttp3.Request.Builder()
                .url("https://passport.bilibili.com/x/passport-login/web/login")
                .post(formBody)
                .build()
            submit(request)
        }
    }

    private suspend fun submit(request: Request) = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val json = Gson().fromJson(response.body?.string().orEmpty(), com.google.gson.JsonObject::class.java)
            val code = json.get("code")?.asInt ?: -1
            check(code == 0) { json.get("message")?.asString ?: "登录失败($code)" }
            val cookies = parseLoginCookies(response.headers("Set-Cookie"))
            check(listOf("SESSDATA", "bili_jct", "DedeUserID").all { !cookies[it].isNullOrBlank() }) {
                json.get("data")?.takeIf { it.isJsonObject }?.asJsonObject?.get("message")
                    ?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
                    ?: "本次登录环境存在风险，无法获取登录凭证"
            }
            cookies
        }
    }
}

internal fun parseLoginCookies(headers: List<String>): Map<String, String> =
    headers.map { it.substringBefore(';') }
        .filter { '=' in it }
        .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
