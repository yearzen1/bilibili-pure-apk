package com.bilibili.pure.data.download

import com.bilibili.pure.domain.model.DownloadInfo
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadHttpTransferTest {
    @get:Rule val folder = TemporaryFolder()
    private val mediaUrl = "https://cdn.example.invalid/video.mp4?token=test"

    private fun transfer(
        file: File,
        onPlan: (TransferPlan) -> Unit = {},
        respond: (Request) -> Response
    ) {
        val client = OkHttpClient.Builder().addInterceptor { respond(it.request()) }.build()
        val info = DownloadInfo("BV_1", "BV", 1, "video", "", 80, "1080P", file.absolutePath)
        runBlocking {
            transferVideo(client, info, mediaUrl, file, file.length(), onPlan) { _, _, _ -> }
        }
    }

    private fun Request.reply(code: Int, type: String?, content: String): Response =
        Response.Builder().request(this).protocol(Protocol.HTTP_1_1)
            .code(code).message("test")
            .apply { if (type != null) header("Content-Type", type) }
            .body(content.toByteArray().toResponseBody(type?.toMediaType())).build()

    @Test fun errorPagesWithHttp200NeverReplaceAPartialVideoOrPublishAPlan() {
        for (type in listOf("text/html; charset=UTF-8", "text/plain", "application/json",
            "application/problem+json", "application/xhtml+xml")) {
            val file = folder.newFile().apply { writeText("AB") }
            var announced = false
            assertThrows(type, IOException::class.java) {
                transfer(file, onPlan = { announced = true }) { it.reply(200, type, "error") }
            }
            assertFalse(type, announced)
            assertEquals(type, "AB", file.readText())
        }
    }

    @Test fun missingUnknownAndBinaryMediaTypesRemainDownloadable() {
        for (type in listOf(null, "application/x-custom", "application/octet-stream", "video/mp4")) {
            val file = folder.newFile()
            transfer(file) { it.reply(200, type, "ABCDE") }
            assertEquals("ABCDE", file.readText())
        }
    }

    @Test fun unsatisfiedRangeRetriesOnceWithoutRangeAndNeverAddsCookies() {
        val file = folder.newFile().apply { writeText("AB") }
        val requests = mutableListOf<Request>()
        transfer(file) { request ->
            requests.add(request)
            if (requests.size == 1) request.reply(416, "text/html", "invalid range")
            else request.reply(200, "video/mp4", "ABCDE")
        }
        assertEquals(listOf("bytes=2-", null), requests.map { it.header("Range") })
        requests.forEach {
            assertNull(it.header("Cookie"))
            assertEquals(mediaUrl, it.url.toString())
            assertEquals("https://www.bilibili.com/", it.header("Referer"))
            assertTrue(it.header("User-Agent").orEmpty().contains("Chrome"))
        }
        assertEquals("ABCDE", file.readText())
    }
}
