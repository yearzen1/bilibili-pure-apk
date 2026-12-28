package com.bilibili.pure.ui.player

import com.bilibili.pure.domain.model.DashData
import com.bilibili.pure.domain.model.DashStream
import com.bilibili.pure.domain.model.PlayUrlInfo
import com.bilibili.pure.domain.model.QualityOption
import com.bilibili.pure.domain.model.SubtitleCue
import com.bilibili.pure.domain.model.VideoPage
import com.bilibili.pure.domain.player.*
import org.junit.Assert.*
import org.junit.Test

class PlaybackSessionTest {
    @Test fun returningToSameEpisodeRejectsBothEarlierRequests() {
        val requests = PlaybackRequests()
        val a = requests.beginEpisode()
        val b = requests.beginEpisode()
        val nextA = requests.beginEpisode()
        assertFalse(requests.acceptsEpisode(a))
        assertFalse(requests.acceptsEpisode(b))
        assertTrue(requests.acceptsEpisode(nextA))
    }

    @Test fun changingAndDisablingSubtitlesInvalidatesPendingContentOnly() {
        val requests = PlaybackRequests()
        val media = requests.beginEpisode()
        val zh = requests.beginSubtitle()
        val en = requests.beginSubtitle()
        assertFalse(requests.acceptsSubtitle(zh))
        assertTrue(requests.acceptsSubtitle(en))
        requests.beginSubtitle() // 关闭
        assertFalse(requests.acceptsSubtitle(en))
        assertTrue(requests.acceptsEpisode(media))
    }

    @Test fun switchingEpisodesInvalidatesSubtitleAndDropsEpisodeResources() {
        val requests = PlaybackRequests()
        val subtitle = requests.beginSubtitle()
        val p1 = VideoPage(101, 1, "one", 50)
        val p2 = VideoPage(102, 2, "two", 120)
        val state = PlayerUiState(
            isLoading = false, currentPage = p1, pages = listOf(p1, p2), localAid = 42,
            videoUrl = "file:///p1", localFiles = mapOf(101L to "/p1", 102L to "/p2"),
            subtitleCues = listOf(SubtitleCue(content = "one")), subtitleEnabled = true,
            currentQuality = QualityOption(64, "720P"), resumePositionMs = 14000
        )
        val bound = state.episode
        requests.beginEpisode()
        val loading = state.loadingEpisode(p2)
        assertFalse(requests.acceptsSubtitle(subtitle))
        assertEquals(BoundEpisode(42, 101), bound)
        assertEquals(BoundEpisode(42, 102), loading.episode)
        assertEquals(state.pages, loading.pages)
        assertEquals(state.localFiles, loading.localFiles)
        assertTrue(loading.isLoading)
        assertNull(loading.videoUrl)
        assertNull(loading.currentQuality)
        assertEquals(0L, loading.resumePositionMs)
        assertTrue(loading.subtitleCues.isEmpty())
        assertFalse(loading.subtitleEnabled)
    }

    @Test fun onlyActualTracksAreOfferedAndLowestBandwidthIsUsed() {
        val qualities = VideoQualities(PlayUrlInfo(
            quality = 80, format = "dash", timelength = 1000,
            accept_quality = listOf(80, 64, 32),
            accept_description = listOf("1080P", "720P", "480P"),
            dash = DashData(video = listOf(
                DashStream(id = 80, baseUrl = ""),
                DashStream(id = 32, baseUrl = "480"),
                DashStream(id = 64, baseUrl = "large", bandwidth = 50),
                DashStream(id = 64, base_url = "small", bandwidth = 30)
            ))
        ))
        assertEquals(listOf(64, 32), qualities.options.map { it.quality })
        assertEquals("720P", qualities.options.first().description)
        assertEquals("small", qualities.streamFor(qualities.options.first())?.getUrl())
        assertNull(qualities.streamFor(QualityOption(80, "1080P")))
    }

    @Test fun usableDashStreamDoesNotRequireDescriptionMetadata() {
        val info = PlayUrlInfo(
            64, "dash", 1000,
            dash = DashData(video = listOf(DashStream(id = 64, baseUrl = "url", height = 720)))
        )
        assertEquals(QualityOption(64, "720P"), VideoQualities(info).options.single())
        val blank = info.copy(accept_quality = listOf(64), accept_description = listOf(" "))
        assertEquals(QualityOption(64, "720P"), VideoQualities(blank).options.single())
        assertTrue(VideoQualities(info.copy(dash = null)).options.isEmpty())
    }

    @Test fun mobilePlaybackRequiresConsentEvenAfterManualPause() {
        assertTrue(needsPlaybackConfirmation(true, false, false, false))
        assertFalse(needsPlaybackConfirmation(true, true, false, false))
        assertFalse(needsPlaybackConfirmation(true, false, false, true))
        assertFalse(needsPlaybackConfirmation(true, false, true, false))
        assertFalse(needsPlaybackConfirmation(false, false, false, false))
    }
}
