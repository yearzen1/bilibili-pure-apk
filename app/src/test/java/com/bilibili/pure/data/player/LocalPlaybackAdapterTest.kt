package com.bilibili.pure.data.player

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalPlaybackAdapterTest {
    @get:Rule val folder = TemporaryFolder()
    private val local = LocalPlaybackAdapter { emptyList() }

    @Test fun loadsOnlyMatchingSubtitleAndToleratesCorruptAuxiliaryFiles() = runBlocking {
        val video = folder.newFile("abc.mp4").apply { writeText("test") }
        val json = """{"body":[{"content":"正确字幕"}]}"""
        folder.newFile("abc_zh.json").writeText(json)
        folder.newFile("abcdef_en.json").writeText(json)
        folder.newFile("abc_de.json").writeText("broken")
        folder.newFile("abc.danmaku.json").writeText("broken")
        val episode = checkNotNull(local.open(video.absolutePath))
        assertEquals("zh", episode.tracks.single().lan)
        assertEquals("正确字幕", episode.cues["zh"]?.single()?.content)
        assertTrue(episode.danmaku.isEmpty())
    }

    @Test fun missingMediaCannotProducePlayableEpisode() = runBlocking {
        assertNull(local.open(folder.root.resolve("missing.mp4").absolutePath))
    }
}
