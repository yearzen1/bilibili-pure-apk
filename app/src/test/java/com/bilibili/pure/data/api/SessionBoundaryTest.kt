package com.bilibili.pure.data.api

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionBoundaryTest {
    // 在内存里重放每一跳会执行的网络拦截器，末端只回显实际发出的请求。
    private val client = BilibiliClient("device") { null }
    private val replay = OkHttpClient.Builder().apply {
        client.httpClient.networkInterceptors.forEach { addInterceptor(it) }
        addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body("".toResponseBody()).build()
        }
    }.build()

    private fun cookieAfterRedirect(url: String): String? {
        val request = Request.Builder().url(url).header("Cookie", "session=test").build()
        return replay.newCall(request).execute().use { it.request.header("Cookie") }
    }

    @Test fun navigationAndApiCheckEveryRedirect() {
        listOf(client.navigationClient, client.httpClient).forEach {
            assertEquals(SessionCookieBoundary, it.networkInterceptors.last())
        }
    }

    @Test fun credentialsStayOnHttpsApiOrigins() {
        assertEquals("session=test", cookieAfterRedirect("https://api.bilibili.com/"))
        assertEquals("session=test", cookieAfterRedirect("https://passport.bilibili.com/"))
        assertNull(cookieAfterRedirect("https://media.example/"))
        assertNull(cookieAfterRedirect("https://api.bilibili.com.example/"))
        assertNull(cookieAfterRedirect("http://api.bilibili.com/"))
        assertNull(cookieAfterRedirect("https://api.bilibili.com:444/"))
    }
}
