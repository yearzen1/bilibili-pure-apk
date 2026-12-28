package com.bilibili.pure.data.danmaku

import com.bilibili.pure.domain.model.DanmakuItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DanmakuFileCodecTest {

    @Test
    fun `segment count rounds up six minute windows`() {
        assertEquals(1, DanmakuFileCodec.segmentCount(1L))
        assertEquals(1, DanmakuFileCodec.segmentCount(360L))
        assertEquals(2, DanmakuFileCodec.segmentCount(361L))
        assertEquals(2, DanmakuFileCodec.segmentCount(720L))
        assertEquals(3, DanmakuFileCodec.segmentCount(721L))
    }

    @Test
    fun `segment count is zero for unknown duration`() {
        assertEquals(0, DanmakuFileCodec.segmentCount(0L))
        assertEquals(0, DanmakuFileCodec.segmentCount(-1L))
    }

    @Test
    fun `sidecar name is based on video file name`() {
        assertEquals("video.danmaku.json", DanmakuFileCodec.sidecarName("video.mp4"))
        assertEquals("视频 1080P.danmaku.json", DanmakuFileCodec.sidecarName("视频 1080P.mp4"))
        assertEquals("video.danmaku.json", DanmakuFileCodec.sidecarName("video"))
    }

    @Test
    fun `subtitle scan excludes video file and danmaku sidecar`() {
        assertFalse(
            DanmakuFileCodec.isSubtitleSidecar(
                fileName = "video.danmaku.json",
                videoFileName = "video.mp4"
            )
        )
        assertFalse(
            DanmakuFileCodec.isSubtitleSidecar(
                fileName = "video.json",
                videoFileName = "video.mp4"
            )
        )
        assertFalse(
            DanmakuFileCodec.isSubtitleSidecar(
                fileName = "other_zh-CN.json",
                videoFileName = "video.mp4"
            )
        )
        assertTrue(
            DanmakuFileCodec.isSubtitleSidecar(
                fileName = "video_zh-CN.json",
                videoFileName = "video.mp4"
            )
        )
    }

    @Test
    fun `encode decode roundtrip preserves segments and fields`() {
        val segments = mapOf(
            1 to listOf(
                DanmakuItem(
                    id = 1L,
                    timeMs = 1_000L,
                    mode = 1,
                    fontSize = 25,
                    color = 0xFFFFFF,
                    text = "第一条"
                )
            ),
            2 to listOf(
                DanmakuItem(
                    id = 2L,
                    timeMs = 360_500L,
                    mode = 5,
                    fontSize = 18,
                    color = 0xE70052,
                    text = "top"
                )
            )
        )

        val decoded = DanmakuFileCodec.decode(DanmakuFileCodec.encode(segments))

        assertEquals(segments, decoded)
    }

    @Test
    fun `decode invalid or blank json returns empty map`() {
        assertTrue(DanmakuFileCodec.decode(null).isEmpty())
        assertTrue(DanmakuFileCodec.decode("").isEmpty())
        assertTrue(DanmakuFileCodec.decode("not json").isEmpty())
    }

    @Test
    fun `write and read sidecar roundtrip`() {
        val dir = Files.createTempDirectory("danmaku-codec").toFile()
        val video = File(dir, "video.mp4").apply { writeText("video") }
        val segments = mapOf(
            1 to listOf(
                DanmakuItem(
                    timeMs = 1_000L,
                    mode = 1,
                    fontSize = 25,
                    color = 0xFFFFFF,
                    text = "roundtrip"
                )
            )
        )

        DanmakuFileCodec.writeTo(video, segments)

        assertTrue(File(dir, "video.danmaku.json").isFile)
        assertEquals(segments, DanmakuFileCodec.readFrom(video))
        dir.deleteRecursively()
    }

    @Test
    fun `read missing sidecar returns empty map`() {
        val dir = Files.createTempDirectory("danmaku-missing").toFile()
        val video = File(dir, "video.mp4").apply { writeText("video") }

        assertTrue(DanmakuFileCodec.readFrom(video).isEmpty())
        dir.deleteRecursively()
    }
}
