package com.bilibili.pure.data.danmaku

import com.bilibili.pure.data.model.DanmakuItem

/**
 * B 站 `x/v2/dm/web/seg.so` 返回的 protobuf 弹幕分段解析器。
 *
 * 只解析渲染需要的字段，避免为了一个接口引入 protobuf 运行时依赖。
 * 顶层是 repeated DanmakuElem（field 1, length-delimited）。
 */
object DanmakuProtoParser {

    fun parse(data: ByteArray): List<DanmakuItem> {
        if (data.isEmpty()) return emptyList()
        return try {
            val cursor = Cursor(data)
            val result = ArrayList<DanmakuItem>()
            while (cursor.hasMore()) {
                val key = cursor.readVarint()
                val field = (key ushr 3).toInt()
                when ((key and 0x7).toInt()) {
                    2 -> {
                        val payload = cursor.readLengthDelimited()
                        if (field == 1) {
                            parseElement(payload)?.let(result::add)
                        }
                    }
                    0 -> cursor.readVarint()
                    1 -> cursor.skip(8)
                    5 -> cursor.skip(4)
                    else -> return emptyList()
                }
            }
            result.sortedBy { it.timeMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseElement(data: ByteArray): DanmakuItem? {
        val cursor = Cursor(data)
        var id = 0L
        var timeMs = -1L
        var mode = 1
        var fontSize = 25
        var color = 0xFFFFFF
        var text = ""

        while (cursor.hasMore()) {
            val key = cursor.readVarint()
            val field = (key ushr 3).toInt()
            when ((key and 0x7).toInt()) {
                0 -> {
                    val value = cursor.readVarint()
                    when (field) {
                        1 -> id = value
                        2 -> timeMs = value
                        3 -> mode = value.toInt()
                        4 -> fontSize = value.toInt()
                        5 -> color = value.toInt() and 0xFFFFFF
                    }
                }
                2 -> {
                    val value = cursor.readLengthDelimited()
                    if (field == 7) text = String(value, Charsets.UTF_8)
                }
                1 -> cursor.skip(8)
                5 -> cursor.skip(4)
                else -> return null
            }
        }

        if (timeMs < 0L || text.isBlank()) return null
        return DanmakuItem(
            id = id,
            timeMs = timeMs,
            mode = mode,
            fontSize = fontSize,
            color = color,
            text = text
        )
    }

    private class Cursor(private val data: ByteArray) {
        var position = 0
            private set

        fun hasMore(): Boolean = position < data.size

        fun readVarint(): Long {
            var result = 0L
            var shift = 0
            while (shift < 64) {
                if (position >= data.size) throw IllegalArgumentException("truncated varint")
                val byte = data[position++].toInt() and 0xFF
                result = result or ((byte and 0x7F).toLong() shl shift)
                if ((byte and 0x80) == 0) return result
                shift += 7
            }
            throw IllegalArgumentException("varint too long")
        }

        fun readLengthDelimited(): ByteArray {
            val length = readVarint()
            if (length < 0L || length > Int.MAX_VALUE) {
                throw IllegalArgumentException("invalid length")
            }
            val end = position + length.toInt()
            if (end < position || end > data.size) {
                throw IllegalArgumentException("truncated payload")
            }
            return data.copyOfRange(position, end).also { position = end }
        }

        fun skip(count: Int) {
            val end = position + count
            if (count < 0 || end < position || end > data.size) {
                throw IllegalArgumentException("truncated skip")
            }
            position = end
        }
    }
}
