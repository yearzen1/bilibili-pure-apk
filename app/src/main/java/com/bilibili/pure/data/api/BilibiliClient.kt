package com.bilibili.pure.data.api

import android.os.Build
import android.util.Log
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.BuildConfig
import com.bilibili.pure.data.local.LoginSession
import com.bilibili.pure.data.model.UserVideoItem
import okhttp3.ConnectionSpec
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.TlsVersion
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 应用级客户端。请求执行时读取当前会话，退出后无需重建网络栈。 */
class BilibiliClient(
    private val buvid3: String,
    private val session: () -> LoginSession?
) {
    private val baseUrl = "https://api.bilibili.com/"


    private var wbiImgKey: String? = null
    private var wbiSubKey: String? = null
    private val wbiFetchedAt = AtomicLong(0L)
    private val wbiTtlMs = 24 * 60 * 60 * 1000L

    private val MIXIN_KEY_ENC_TAB = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
        27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
        37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
        22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52
    )

    private var buvidActivated = false

    fun activateBuvidIfNeeded(scope: CoroutineScope) {
        if (buvidActivated || buvid3.isBlank()) return
        buvidActivated = true
        scope.launch(Dispatchers.IO) {
            try {
                val randBytes = List(50) { ('0'..'9').random() }
                val payload = org.json.JSONObject().apply {
                    put("3064", 1)
                    put("39c8", "333.1387.fp.risk")
                    put("3c43", org.json.JSONObject().apply {
                        put("adca", "Linux")
                        put("bfe9", randBytes.joinToString("").takeLast(50))
                    })
                }
                val response = api.activateBuvid(payload.toString())
                if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "buvid activated: code=${response.code}")
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.w(BilibiliApp.TAG, "buvid activation failed", e)
            }
        }
    }

    internal val navigationClient by lazy {
        OkHttpClient.Builder()
            .addNetworkInterceptor(SessionCookieBoundary)
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val orig = chain.request()
                val loginCookies = session()?.cookies.orEmpty()
                val builder = orig.newBuilder()
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                    .header("Referer", "https://www.bilibili.com/")
                    .header("Cookie", "buvid3=$buvid3${if (loginCookies.isNotEmpty()) "; $loginCookies" else ""}")
                chain.proceed(builder.build())
            }
            .build()
    }

    private fun fetchWbiKeys(): Pair<String, String>? {
        return try {
            val request = okhttp3.Request.Builder()
                .url("${baseUrl}x/web-interface/nav")
                .build()
            val body = navigationClient.newCall(request).execute().use { it.body?.string() }
            if (body != null) {
                val navResp = com.google.gson.Gson().fromJson(body, java.util.Map::class.java)
                val data = navResp["data"] as? java.util.Map<*, *>
                val wbiImg = data?.get("wbi_img") as? java.util.Map<*, *>
                val imgUrl = wbiImg?.get("img_url") as? String
                val subUrl = wbiImg?.get("sub_url") as? String
                if (imgUrl != null && subUrl != null) {
                    val imgKey = imgUrl.substringAfterLast("/").removeSuffix(".png")
                    val subKey = subUrl.substringAfterLast("/").removeSuffix(".png")
                    Pair(imgKey, subKey)
                } else {
                    if (BuildConfig.DEBUG) Log.w(BilibiliApp.TAG, "WBI keys not found in nav response")
                    null
                }
            } else {
                null
            }
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.e(BilibiliApp.TAG, "fetchWbiKeys failed", e)
            null
        }
    }

    private fun getWbiKeys(): Pair<String, String>? {
        val now = System.currentTimeMillis()
        if (now - wbiFetchedAt.get() > wbiTtlMs || wbiImgKey == null || wbiSubKey == null) {
            val keys = fetchWbiKeys()
            if (keys != null) {
                wbiImgKey = keys.first
                wbiSubKey = keys.second
                wbiFetchedAt.set(now)
                if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "WBI keys refreshed: img=$wbiImgKey sub=$wbiSubKey")
            }
        }
        return if (wbiImgKey != null && wbiSubKey != null) {
            Pair(wbiImgKey!!, wbiSubKey!!)
        } else {
            null
        }
    }

    private fun encodeUriComponent(s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            when (c) {
                in 'A'..'Z', in 'a'..'z', in '0'..'9', '-', '_', '.', '~' -> sb.append(c)
                ' ' -> sb.append("%20")
                else -> {
                    for (b in c.toString().encodeToByteArray()) {
                        sb.append('%')
                        sb.append((b.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun wbiSign(params: Map<String, String>): String? {
        val keys = getWbiKeys() ?: return null
        val rawKey = keys.first + keys.second
        val mixinKey = MIXIN_KEY_ENC_TAB.map { rawKey[it] }.joinToString("").take(32)

        val mutableParams = params.toMutableMap()
        val wts = (System.currentTimeMillis() / 1000L).toString()
        mutableParams["wts"] = wts

        val sortedKeys = mutableParams.keys.sorted()
        val queryParts = sortedKeys.joinToString("&") { key ->
            val encodedKey = encodeUriComponent(key)
            var encodedValue = encodeUriComponent(mutableParams[key] ?: "")
            encodedValue = encodedValue.replace("!", "")
                .replace("'", "")
                .replace("(", "")
                .replace(")", "")
                .replace("*", "")
            "$encodedKey=$encodedValue"
        }

        val signStr = queryParts + mixinKey
        val md5 = MessageDigest.getInstance("MD5")
        val wRid = md5.digest(signStr.encodeToByteArray()).joinToString("") {
            (it.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
        return "$queryParts&w_rid=$wRid"
    }

    private class RateLimitInterceptor : Interceptor {
        @Volatile private var lastRequestAt = 0L
        override fun intercept(chain: Interceptor.Chain): Response {
            val isApi = chain.request().url.host in setOf("api.bilibili.com", "passport.bilibili.com")
            if (isApi) {
                val elapsed = System.currentTimeMillis() - lastRequestAt
                val wait = MIN_API_INTERVAL_MS - elapsed
                if (wait > 0) {
                    try { Thread.sleep(wait) } catch (_: InterruptedException) {}
                }
            }
            val response = chain.proceed(chain.request())
            if (isApi) lastRequestAt = System.currentTimeMillis()
            return response
        }
        companion object {
            private const val MIN_API_INTERVAL_MS = 300L
        }
    }

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addNetworkInterceptor(SessionCookieBoundary)
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectionSpecs(listOf(
                ConnectionSpec.Builder(ConnectionSpec.RESTRICTED_TLS)
                    .tlsVersions(TlsVersion.TLS_1_2)
                    .supportsTlsExtensions(true)
                    .build()
            ))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val orig = chain.request()
                val owner = orig.tag(LoginSession::class.java)
                val current = session()
                if (owner != null && owner !== current) throw java.io.IOException("Session changed")
                val loginCookies = current?.cookies.orEmpty()
                val url = orig.url.toString()
                val isCdn = orig.url.host !in setOf("api.bilibili.com", "passport.bilibili.com")
                val isSpaceApi = !isCdn && ((url.contains("/x/space/") && !url.contains("acc/info")) || url.contains("/web-space/"))
                val spaceOrigin = "https://space.bilibili.com"
                val apiOrigin = "https://www.bilibili.com"
                val builder = orig.newBuilder()
                    .header("Referer", if (isSpaceApi) "$spaceOrigin/" else "$apiOrigin/")
                if (isCdn) {
                    builder.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                } else if (isSpaceApi) {
                    // Space APIs: Safari desktop UA (like PiliPlus), no sec-ch-ua headers
                    builder.header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.2 Safari/605.1.15")
                        .header("Origin", spaceOrigin)
                        .header("Cookie", buildString {
                            append("buvid3=$buvid3; buvid4=$buvid3")
                            if (loginCookies.isNotEmpty()) {
                                append("; $loginCookies")
                            }
                        })
                        .header("Accept", "application/json, text/plain, */*")
                        .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                } else {
                    builder.header("User-Agent", "Mozilla/5.0 (Linux; Android ${Build.VERSION.SDK_INT}; ${Build.MANUFACTURER} ${Build.MODEL}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                        .header("Origin", apiOrigin)
                        .header("Cookie", buildString {
                            append("buvid3=$buvid3; buvid4=$buvid3")
                            if (loginCookies.isNotEmpty()) {
                                append("; $loginCookies")
                            }
                        })
                        .header("Accept", "application/json, text/plain, */*")
                        .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                }
                // WBI signing for endpoints that require w_rid/wts
                // Note: seasons_archives_list does NOT need WBI (verified via PiliPlus)
                if (!isCdn && (url.contains("/wbi/") || url.contains("search/type") || url.contains("seasons_series_list") || url.contains("article/view"))) {
                    val httpUrl = url.toHttpUrlOrNull()
                    if (httpUrl != null) {
                        val params = mutableMapOf<String, String>()
                        for (i in 0 until httpUrl.querySize) {
                            httpUrl.queryParameterName(i)?.let { name ->
                                httpUrl.queryParameterValue(i)?.let { value ->
                                    params[name] = value
                                }
                            }
                        }
                        val wbiResult = wbiSign(params)
                        if (wbiResult != null) {
                            val newUrl = httpUrl.newBuilder()
                                .encodedQuery(wbiResult)
                                .build()
                            builder.url(newUrl)
                        }
                    }
                }
                chain.proceed(builder.build())
            }
            .addInterceptor(RateLimitInterceptor())
            .addInterceptor(RetryInterceptor())
            .build()
    }

    val api: BilibiliApi by lazy {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(httpClient)
            .addConverterFactory(
                GsonConverterFactory.create(
                    com.google.gson.GsonBuilder()
                        .registerTypeAdapter(UserVideoItem::class.java, UserVideoItem.deserializer)
                        .create()
                )
            )
            .build()
            .create(BilibiliApi::class.java)
    }
}
