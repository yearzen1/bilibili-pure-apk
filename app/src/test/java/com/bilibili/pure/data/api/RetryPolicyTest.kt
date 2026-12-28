package com.bilibili.pure.data.api

import org.junit.Assert.*
import org.junit.Test
import okhttp3.*
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody.Companion.toResponseBody

class RetryPolicyTest {
    @Test fun interceptorRetriesReadsButSubmitsWritesOnlyOnce() {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor(RetryInterceptor()).addInterceptor { chain ->
            calls++
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(429).message("Busy").header("Retry-After", "0").body("".toResponseBody()).build()
        }.build()
        val request = Request.Builder().url("https://example.invalid/").build()
        client.newCall(request).execute().use { assertEquals(429, it.code) }
        assertEquals(4, calls)
        calls = 0
        client.newCall(request.newBuilder().post("".toRequestBody()).build()).execute().close()
        assertEquals(1, calls)
    }

    @Test fun respectSecondsAndDates() {
        assertEquals(30_000L, RetryPolicy.delayMs("GET", 429, 0, "30", 0))
        assertEquals(2000L, RetryPolicy.delayMs("GET", 429, 0, "Thu, 01 Jan 1970 00:00:03 GMT", 1000))
        assertEquals(4000L, RetryPolicy.delayMs("GET", 412, 1, null, 0))
    }

    @Test fun neverReplayWritesOrExceedBudget() {
        assertNull(RetryPolicy.delayMs("POST", 429, 0, "1", 0))
        assertNull(RetryPolicy.delayMs("GET", 429, 3, "1", 0))
        assertNull(RetryPolicy.delayMs("GET", 429, 0, "60", 0))
        assertNull(RetryPolicy.delayMs("GET", 429, 0, "-1", 0))
        assertNull(RetryPolicy.delayMs("GET", 404, 0, null, 0))
    }
}
