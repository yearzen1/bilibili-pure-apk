package com.bilibili.pure.data.api

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class RetryInterceptorTimingTest {
    // 终端拦截器模拟响应，所有请求在进程内完成。
    private fun attempts(status: Int, write: Boolean, delay: () -> String): List<Long> {
        val starts = mutableListOf<Long>()
        val client = OkHttpClient.Builder()
            .addInterceptor(RetryInterceptor())
            .addInterceptor { chain ->
                starts += System.currentTimeMillis()
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(if (starts.size == 1) status else 200).message("Test")
                    .header("Retry-After", delay()).body("".toResponseBody()).build()
            }.build()
        val request = Request.Builder().url("https://example.invalid/")
        if (write) request.post("".toRequestBody())
        client.newCall(request.build()).execute().close()
        return starts
    }

    @Test fun writeOperationsAreNotReplayed() {
        for (code in listOf(412, 429)) assertEquals(1, attempts(code, true) { "0" }.size)
    }

    @Test fun readsWaitUntilTheAdvertisedSecondOrHttpDate() {
        val delta = attempts(429, false) { "1" }
        assertEquals(2, delta.size)
        assertTrue(delta.last() - delta.first() >= 980)
        val deadline = (System.currentTimeMillis() / 1000 + 2) * 1000
        val date = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
        }.format(Date(deadline))
        val absolute = attempts(429, false) { date }
        assertEquals(2, absolute.size)
        assertTrue(absolute.last() >= deadline - 20)
    }
}
