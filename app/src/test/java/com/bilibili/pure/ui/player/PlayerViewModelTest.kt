package com.bilibili.pure.ui.player

import com.bilibili.pure.domain.model.*
import com.bilibili.pure.domain.player.*
import com.bilibili.pure.domain.port.PlaybackPort
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val fixture = PlaybackFixture()
    private lateinit var vm: PlayerViewModel
    private val state get() = vm.uiState.value

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        vm = PlayerViewModel(fixture, fixture, fixture)
    }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun lastPageWinsOverLateSuccessAndSubtitles() = switchPages(Result.success(media(2)))

    @Test fun lastPageWinsOverLateFailureAndSubtitles() = switchPages(Result.failure(Exception("late")))

    private fun switchPages(late: Result<PlayUrlInfo>) = runTest {
        vm.load("BV")
        runCurrent()
        fixture.streams.getValue(1).complete(Result.success(media(1)))
        runCurrent()
        assertEquals("subtitle-1", state.subtitleCues.single().content)
        val bound = checkNotNull(state.episode)
        vm.selectPage(fixture.pages[1])
        assertNull(state.videoUrl)
        assertTrue(state.subtitleCues.isEmpty())
        runCurrent()
        vm.selectPage(fixture.pages[2])
        runCurrent()
        vm.reportProgress(bound, 42_000L, 90_000L)
        vm.reportProgress(null, 41_000L, 90_000L)
        assertEquals(mapOf(1L to 42_000L), fixture.positions)
        fixture.streams.getValue(3).complete(Result.success(media(3)))
        runCurrent()
        assertEquals("video-3-64", state.videoUrl)
        assertEquals("audio-3", state.dashAudio?.getUrl())
        assertEquals("subtitle-3", state.subtitleCues.single().content)
        assertEquals(3_000L, state.resumePositionMs)
        val latest = state
        fixture.streams.getValue(2).complete(late)
        fixture.pendingSubtitle.complete("subtitle-2")
        runCurrent()
        assertEquals(latest, state)
        vm.selectPage(fixture.pages.first())
        runCurrent()
        assertEquals(42_000L, state.resumePositionMs)
        assertEquals("subtitle-1", state.subtitleCues.single().content)
    }

    @Test fun missingAdvertisedQualityCannotReplaceTheActualTrack() = runTest {
        vm.load("BV")
        runCurrent()
        fixture.streams.getValue(1).complete(Result.success(media(1)))
        runCurrent()
        val actual = QualityOption(64, "720P")
        assertEquals(listOf(actual), state.availableQualities)
        assertEquals(actual, state.currentQuality)
        vm.selectQuality(QualityOption(80, "1080P"))
        assertEquals(actual, state.currentQuality)
        assertEquals(64, state.dashVideo?.id)
        assertEquals("video-1-64", state.videoUrl)
    }

    @Test fun manualQualityChangeKeepsAudioAndSubtitle() = runTest {
        vm.load("BV")
        runCurrent()
        fixture.streams.getValue(1).complete(Result.success(media(1, listOf(64, 80))))
        runCurrent()
        assertEquals(80, state.currentQuality?.quality)
        vm.selectQuality(state.availableQualities.last())
        assertEquals("720P", state.currentQuality?.description)
        assertEquals("video-1-64", state.videoUrl)
        assertEquals("audio-1", state.dashAudio?.getUrl())
        assertEquals("subtitle-1", state.subtitleCues.single().content)
    }

    @Test fun noTracksShowsAnErrorWithoutSubtitleAndCanBeRetried() = runTest {
        vm.load("BV")
        runCurrent()
        fixture.streams.getValue(1).complete(Result.success(media(1, emptyList())))
        runCurrent()
        assertFalse(state.isLoading)
        assertFalse(state.error.isNullOrBlank())
        assertNull(state.videoUrl)
        assertTrue(state.subtitleCues.isEmpty())
        fixture.streams[1] = CompletableDeferred(Result.success(media(1)))
        vm.load("BV", state.currentPage?.cid)
        runCurrent()
        assertNull(state.error)
        assertEquals("video-1-64", state.videoUrl)
    }

    @Test fun blankServerMessageStillShowsAnError() = runTest {
        vm.load("BV")
        runCurrent()
        fixture.streams.getValue(1).complete(Result.failure(Exception(" ")))
        runCurrent()
        assertFalse(state.error.isNullOrBlank())
    }

    @Test fun lateSubtitlesCannotCoverAPlaybackError() = runTest {
        vm.load("BV", 2)
        runCurrent()
        fixture.streams.getValue(2).complete(Result.success(media(2)))
        runCurrent()
        vm.playbackFailed()
        fixture.pendingSubtitle.complete("late")
        runCurrent()
        assertFalse(state.error.isNullOrBlank())
        assertNull(state.videoUrl)
        assertNull(state.dashAudio)
        assertNull(state.currentQuality)
        assertFalse(state.subtitleEnabled)
        assertTrue(state.subtitleCues.isEmpty())
    }

    private fun media(page: Int, qualities: List<Int> = listOf(64)) = PlayUrlInfo(
        80, "dash", 90_000, listOf(80, 64), listOf("1080P", "720P"),
        dash = DashData(
            video = qualities.map { DashStream(id = it, baseUrl = "video-$page-$it") },
            audio = listOf(DashStream(baseUrl = "audio-$page"))
        )
    )

    private class PlaybackFixture : PlaybackPort, PlaybackPreferencesPort, LocalPlaybackPort {
        val pages = (1..3).map { VideoPage(it.toLong(), it, "page", 90) }
        val streams = pages.associate { it.cid to CompletableDeferred<Result<PlayUrlInfo>>() }.toMutableMap()
        val pendingSubtitle = CompletableDeferred<String>()
        val positions = mutableMapOf<Long, Long>()

        override suspend fun getVideoInfo(bvid: String) = Result.success(
            VideoInfo(bvid, 10, "video", "", "", VideoOwner(1, "", ""), VideoStat(), 1, pages = pages)
        )
        override suspend fun getPlayUrlDash(bvid: String, cid: Long) = streams.getValue(cid).await()
        override suspend fun getSubtitleTracks(aid: Long, cid: Long) =
            Result.success(listOf(SubtitleTrack(cid, "zh", "中文", "subtitle-$cid", 0)))
        override suspend fun getSubtitleContent(url: String): Result<SubtitleBody> {
            val text = if (url == "subtitle-2") pendingSubtitle.await() else url
            return Result.success(SubtitleBody(body = listOf(SubtitleCue(content = text))))
        }
        override suspend fun getVideoShot(aid: Long, cid: Long) = Result.success(VideoShot())
        override suspend fun getPlayUrl(bvid: String, cid: Long, qn: Int) = error("unused")
        override suspend fun getDanmakuSegment(aid: Long, cid: Long, segmentIndex: Int) = error("unused")
        override suspend fun playlist(bvid: String, cid: Long?) = error("unused")
        override suspend fun open(path: String) = error("unused")

        override fun flush() = Unit
        override fun lastCid(aid: Long): Long? = null
        override fun resumeMs(aid: Long, cid: Long) = positions[cid] ?: cid * 1_000L
        override fun report(aid: Long, cid: Long, seconds: Long, duration: Long) {
            positions[cid] = seconds * 1_000L
        }
        override fun subtitles(aid: Long, cid: Long) = SubtitleSettings("zh", true, 0f, 0f)
        override fun saveSubtitles(aid: Long, cid: Long, settings: SubtitleSettings) = Unit
    }
}
