package com.bilibili.pure.data.model

import com.bilibili.pure.domain.model.DownloadInfo

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadInfoDurationTest {

    @Test
    fun `old download json without duration parses as zero`() {
        val json = """
            {
              "id": "BV1xx_cid",
              "bvid": "BV1xx",
              "cid": 123,
              "title": "video",
              "cover": "",
              "quality": 80,
              "qualityDesc": "1080P",
              "filePath": "/tmp/video.mp4"
            }
        """.trimIndent()

        val info = Gson().fromJson(json, DownloadInfo::class.java)

        assertEquals(0L, info.durationSec)
    }

    @Test
    fun `duration survives json roundtrip`() {
        val info = DownloadInfo(
            id = "BV1xx_cid",
            bvid = "BV1xx",
            cid = 123,
            title = "video",
            cover = "",
            quality = 80,
            qualityDesc = "1080P",
            filePath = "/tmp/video.mp4",
            durationSec = 601L
        )

        val decoded = Gson().fromJson(Gson().toJson(info), DownloadInfo::class.java)

        assertEquals(601L, decoded.durationSec)
    }
}
