package com.bilibili.pure.ui.downloads

import org.junit.Assert.assertEquals
import org.junit.Test

class StorageSizeTest {
    @Test
    fun cardKeepsNumberAndUnitTogether() {
        assertEquals("0\u00a0B", formatFileSize(0, "\u00a0"))
        for ((bytes, unit) in listOf(1024L to "KB", 1L.shl(20) to "MB", 1L.shl(30) to "GB")) {
            val number = if (unit == "GB") "%.2f".format(1.0) else "%.1f".format(1.0)
            assertEquals("$number\u00a0$unit", formatFileSize(bytes, "\u00a0"))
            assertEquals("$number$unit", formatFileSize(bytes))
        }
        assertEquals("未知大小", formatFileSize(-1, "\u00a0"))
    }
}
