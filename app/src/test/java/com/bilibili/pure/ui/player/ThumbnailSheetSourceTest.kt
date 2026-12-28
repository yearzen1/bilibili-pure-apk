package com.bilibili.pure.ui.player

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThumbnailSheetSourceTest {
    private fun source(code: Int) = ThumbnailSheetSource(OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        assertEquals("https://www.bilibili.com/", request.header("Referer"))
        assertEquals("example.invalid", request.url.host)
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(code).message("test").body("sheet".toResponseBody()).build()
    }.build())

    @Test fun loadsSheetUsingInjectedMediaClient() {
        assertArrayEquals("sheet".toByteArray(), source(200).fetch("https://example.invalid/sheet"))
    }

    @Test fun httpFailureDoesNotCacheErrorPageAsImage() {
        assertNull(source(403).fetch("https://example.invalid/sheet"))
    }
}
