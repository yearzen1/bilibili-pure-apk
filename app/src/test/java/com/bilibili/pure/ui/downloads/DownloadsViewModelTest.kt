package com.bilibili.pure.ui.downloads

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.bilibili.pure.domain.download.BatchPageInfo
import com.bilibili.pure.domain.download.DownloadPort
import com.bilibili.pure.domain.download.DownloadStart
import com.bilibili.pure.domain.model.DownloadInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadsViewModelTest {
    @Test fun injectedQueueRefreshesGroupedPagesAndReleasesListener() {
        val downloads = FakeDownloads()
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { DownloadsViewModel(downloads) } }
        val model = ViewModelProvider(store, factory)[DownloadsViewModel::class.java]
        model.load()
        val group = (model.items.value.single() as DownloadListItem.Group).group
        assertEquals(listOf(1, 2), group.downloads.map { it.page })

        assertTrue(model.resumeDownload(group.downloads.first()).orEmpty().contains("下载服务"))
        model.deleteGroup(group)
        assertTrue(downloads.pages.isEmpty())
        assertTrue(model.items.value.isEmpty())
        store.clear()
        assertNull(downloads.onChange)
    }

    private class FakeDownloads : DownloadPort {
        var onChange: (() -> Unit)? = null
        val pages = (2 downTo 1).map { page ->
            DownloadInfo(
                "BV1_$page", "BV1", page.toLong(), "title", "", 80, "1080P",
                "/downloads/$page.mp4", page = page
            )
        }.toMutableList()

        override fun observeChanges(listener: () -> Unit): () -> Unit {
            onChange = listener
            return { onChange = null }
        }

        override fun getDownloads() = pages.toList()

        override fun deleteDownload(id: String) {
            pages.removeAll { it.id == id }
            onChange?.invoke()
        }

        override fun getDownload(id: String) = pages.find { it.id == id }
        override fun clearCompleted() = error("unexpected")
        override fun pauseDownload(id: String) = error("unexpected")
        override fun resumeDownload(id: String) = DownloadStart.ServiceUnavailable
        override fun startBatchDownload(
            bvid: String, videoTitle: String, cover: String, pages: List<BatchPageInfo>,
            quality: Int, qualityDesc: String
        ): DownloadStart = error("unexpected")
    }
}
