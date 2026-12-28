package com.bilibili.pure.ui.player

import com.bilibili.pure.domain.model.*
import com.bilibili.pure.domain.player.*
import org.junit.Assert.*
import org.junit.Test

class PlaybackPolicyTest {
    private val p1 = VideoPage(10, 1, "第一集", 100)
    private val p2 = VideoPage(20, 2, "第二集", 130)
    private val video = VideoInfo("BV", 9, "video", "", "", VideoOwner(1, "", ""), VideoStat(), 10,
        pages = listOf(p1, p2))

    @Test fun explicitPageThenLastViewedThenFirstAvailable() {
        assertEquals(p1, onlinePlaylist(video, 10, 20).selected)
        assertEquals(p2, onlinePlaylist(video, 30, 20).selected)
        assertEquals(p1, onlinePlaylist(video, null, 30).selected)
        assertEquals(10L, onlinePlaylist(video.copy(pages = null), null, null).selected.cid)
    }

    @Test fun localPlaylistRequiresExactRequestedEpisodeAndIgnoresUnfinishedDownloads() {
        fun saved(page: VideoPage) = DownloadInfo(
            id = "BV_${page.cid}", bvid = "BV", cid = page.cid, title = "video", cover = "",
            quality = 64, qualityDesc = "720P", filePath = "/${page.cid}.mp4", page = page.page,
            part = page.part, durationSec = page.duration, aid = 9, status = DownloadInfo.STATUS_COMPLETED
        )
        val records = listOf(saved(p2), saved(p1), saved(p1).copy(bvid = "else", cid = 30),
            saved(p2).copy(status = DownloadInfo.STATUS_PENDING, cid = 40))
        val list = checkNotNull(localPlaylist(records, "BV", 20))
        assertEquals(listOf(p1, p2), list.pages)
        assertEquals(p2, list.selected)
        assertEquals("/20.mp4", list.files[20L])
        assertNull(localPlaylist(records, "BV", 30))
        assertNull(localPlaylist(records, "BV", 40))
        assertNull(localPlaylist(emptyList(), "BV", null))
    }

    @Test fun invalidDashFallsBackToProgressiveWithNoPhantomTracks() {
        val raw = PlayUrlInfo(64, "dash", 50,
            dash = DashData(video = emptyList(), audio = listOf(DashStream(baseUrl = "audio"))),
            durl = listOf(DurlItem("file", 10, 20)))
        val selected = checkNotNull(selectMedia(raw))
        assertEquals("file", selected.url)
        assertNull(selected.audio)
        assertNull(selected.video)
        assertNull(selectMedia(raw.copy(durl = null)))
    }

    @Test fun blankAudioTrackIsSkippedForPlayableFallback() {
        val raw = PlayUrlInfo(64, "dash", 50,
            dash = DashData(video = listOf(DashStream(id = 64, baseUrl = "video")),
                audio = listOf(DashStream(), DashStream(baseUrl = "audio"))))
        val selected = checkNotNull(selectMedia(raw))
        assertEquals("video", selected.url)
        assertEquals("audio", selected.audio?.getUrl())
    }

    @Test fun mediaBindingTransfersPositionOnlyWithinSameEpisode() {
        val current = BoundEpisode(5, 20)
        assertEquals(1000L, current.startPositionMs(current, 1000, 3000))
        assertEquals(3000L, current.startPositionMs(BoundEpisode(5, 10), 1000, 3000))
        assertEquals(3000L, current.startPositionMs(null, 1000, 3000))
        assertEquals(0L, current.startPositionMs(current, -1, 3000))
    }
}
