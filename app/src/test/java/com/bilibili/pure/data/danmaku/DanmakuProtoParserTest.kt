package com.bilibili.pure.data.danmaku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DanmakuProtoParserTest {

    @Test
    fun `parse single element extracts fields`() {
        val bytes = element(
            id = 34576873522987015L,
            progressMs = 95_453L,
            mode = 1L,
            fontSize = 25L,
            color = 0xFFFFFFL,
            text = "80年代迪厅必放金曲"
        )

        val result = DanmakuProtoParser.parse(bytes)

        assertEquals(1, result.size)
        with(result[0]) {
            assertEquals(34576873522987015L, id)
            assertEquals(95_453L, timeMs)
            assertEquals(1, mode)
            assertEquals(25, fontSize)
            assertEquals(0xFFFFFF, color)
            assertEquals("80年代迪厅必放金曲", text)
        }
    }

    @Test
    fun `parse multiple elements sorts by progress`() {
        val bytes = element(progressMs = 5_000L, text = "later") +
            element(progressMs = 1_000L, text = "earlier")

        val result = DanmakuProtoParser.parse(bytes)

        assertEquals(listOf("earlier", "later"), result.map { it.text })
    }

    @Test
    fun `parse skips unknown fields`() {
        val bytes = element(
            progressMs = 1_000L,
            text = "hello",
            extra = fieldVarint(99, 123L) + fieldBytes(100, byteArrayOf(1, 2, 3))
        )

        val result = DanmakuProtoParser.parse(bytes)

        assertEquals(1, result.size)
        assertEquals("hello", result[0].text)
    }

    @Test
    fun `parse filters blank content`() {
        val bytes = element(progressMs = 1_000L, text = "  ") +
            element(progressMs = 2_000L, text = "ok")

        val result = DanmakuProtoParser.parse(bytes)

        assertEquals(listOf("ok"), result.map { it.text })
    }

    @Test
    fun `parse empty bytes returns empty list`() {
        assertTrue(DanmakuProtoParser.parse(ByteArray(0)).isEmpty())
    }

    @Test
    fun `parse truncated payload returns empty list`() {
        val bytes = element(progressMs = 1_000L, text = "hello").copyOf(8)

        assertTrue(DanmakuProtoParser.parse(bytes).isEmpty())
    }

    private fun element(
        id: Long = 1L,
        progressMs: Long,
        mode: Long = 1L,
        fontSize: Long = 25L,
        color: Long = 0xFFFFFFL,
        text: String,
        extra: ByteArray = ByteArray(0)
    ): ByteArray {
        val body = fieldVarint(1, id) +
            fieldVarint(2, progressMs) +
            fieldVarint(3, mode) +
            fieldVarint(4, fontSize) +
            fieldVarint(5, color) +
            fieldBytes(7, text.toByteArray(Charsets.UTF_8)) +
            extra
        return fieldBytes(1, body)
    }

    private fun fieldVarint(field: Int, value: Long): ByteArray =
        varint((field.toLong() shl 3) or 0L) + varint(value)

    private fun fieldBytes(field: Int, value: ByteArray): ByteArray =
        varint((field.toLong() shl 3) or 2L) + varint(value.size.toLong()) + value

    private fun varint(value: Long): ByteArray {
        var v = value
        val out = ArrayList<Byte>()
        while (true) {
            val b = (v and 0x7F).toInt()
            v = v ushr 7
            if (v == 0L) {
                out.add(b.toByte())
                break
            }
            out.add((b or 0x80).toByte())
        }
        return out.toByteArray()
    }
}
