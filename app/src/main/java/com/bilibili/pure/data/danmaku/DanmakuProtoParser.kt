package com.bilibili.pure.data.danmaku

import com.bilibili.pure.domain.model.DanmakuItem

/**
 * B 站 `x/v2/dm/web/seg.so` 返回的 protobuf 弹幕分段解析器。
 *
 * 只解析渲染需要的字段，避免为了一个接口引入 protobuf 运行时依赖。
 * 顶层是 repeated DanmakuElem（field 1, length-delimited）。
 *
 * 分段可能包含数千条弹幕，这里用「原数组 + 窗口」的游标解析，
 * 不再为每个元素 copy 一份 ByteArray，文本也直接按 offset 解码。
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

    private fun parseElement(cursor: Cursor): DanmakuItem? {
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
                    if (field == 7) text = cursor.readString() else cursor.readLengthDelimited()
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

    /** 一段 byte 区间上的只读游标；嵌套消息只移动窗口，不复制数据。 */
    private class Cursor(
        private val data: ByteArray,
        start: Int = 0,
        private val end: Int = data.size
    ) {
        var position = start
            private set

        fun hasMore(): Boolean = position < end

        fun readVarint(): Long {
            var result = 0L
            var shift = 0
            while (shift < 64) {
                if (position >= end) throw IllegalArgumentException("truncated varint")
                val byte = data[position++].toInt() and 0xFF
                result = result or ((byte and 0x7F).toLong() shl shift)
                if ((byte and 0x80) == 0) return result
                shift += 7
            }
            throw IllegalArgumentException("varint too long")
        }

        /** 读出一个嵌套消息的窗口，返回落在父窗口内的子游标。 */
        fun readLengthDelimited(): Cursor {
            val length = readLength()
            val start = position
            return Cursor(data, start, start + length).also { position = start + length }
        }

        /** 读出 UTF-8 字符串，直接从原数组按 offset 解码，避免中间 ByteArray。 */
        fun readString(): String {
            val length = readLength()
            val start = position
            position = start + length
            return String(data, start, length, Charsets.UTF_8)
        }

        fun skip(count: Int) {
            val next = position + count
            if (count < 0 || next < position || next > end) {
                throw IllegalArgumentException("truncated skip")
            }
            position = next
        }

        private fun readLength(): Int {
            val length = readVarint()
            if (length < 0L || length > Int.MAX_VALUE) {
                throw IllegalArgumentException("invalid length")
            }
            val size = length.toInt()
            if (position + size < position || position + size > end) {
                throw IllegalArgumentException("truncated payload")
            }
            return size
        }
    }
}
