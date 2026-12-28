package com.bilibili.pure.data.download

import com.bilibili.pure.ui.downloads.DownloadsViewModel
import org.junit.Assert.*
import org.junit.Test

class DownloadBoundariesTest {
    @Test fun downloadListTakesOnlyTheDomainPort() {
        val parameters = DownloadsViewModel::class.java.constructors.single().parameterTypes
        assertEquals(listOf("com.bilibili.pure.domain.download.DownloadPort"), parameters.map { it.name })
    }

    @Test fun downloadManagerDoesNotOwnPreferencesOrSerialization() {
        val implementations = DownloadManager::class.java.declaredFields.map { it.type.name }
        assertFalse("持久化应由独立的存储实现负责", "android.content.SharedPreferences" in implementations)
        assertFalse("序列化应由独立的存储实现负责", "com.google.gson.Gson" in implementations)
    }
}
