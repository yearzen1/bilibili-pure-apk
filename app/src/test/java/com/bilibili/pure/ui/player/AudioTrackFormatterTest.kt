package com.bilibili.pure.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioTrackFormatterTest {

    @Test
    fun `label uses explicit track label`() {
        val descriptor = AudioTrackDescriptor(
            label = "导演评论",
            codecs = "mp4a.40.2",
            channelCount = 2,
            sampleRate = 44100
        )

        assertEquals("导演评论", AudioTrackFormatter.label(descriptor, index = 0, total = 2))
    }

    @Test
    fun `label falls back to default for a single track`() {
        val descriptor = AudioTrackDescriptor(
            label = "",
            codecs = "mp4a.40.2",
            channelCount = 2,
            sampleRate = 44100
        )

        assertEquals("默认音轨", AudioTrackFormatter.label(descriptor, index = 0, total = 1))
    }

    @Test
    fun `label falls back to index for multiple tracks`() {
        val descriptor = AudioTrackDescriptor(
            label = null,
            codecs = "mp4a.40.2",
            channelCount = 2,
            sampleRate = 44100
        )

        assertEquals("音轨 2", AudioTrackFormatter.label(descriptor, index = 1, total = 2))
    }

    @Test
    fun `detail formats aac stereo and sample rate`() {
        val descriptor = AudioTrackDescriptor(
            label = null,
            codecs = "mp4a.40.2",
            channelCount = 2,
            sampleRate = 44100
        )

        assertEquals("AAC · 立体声 · 44.1kHz", AudioTrackFormatter.detail(descriptor))
    }

    @Test
    fun `detail formats mono and drops trailing zero sample rate`() {
        val descriptor = AudioTrackDescriptor(
            label = null,
            codecs = "opus",
            channelCount = 1,
            sampleRate = 48000
        )

        assertEquals("Opus · 单声道 · 48kHz", AudioTrackFormatter.detail(descriptor))
    }

    @Test
    fun `detail omits missing information`() {
        val descriptor = AudioTrackDescriptor(
            label = null,
            codecs = "mp4a.40.2",
            channelCount = 0,
            sampleRate = 0
        )

        assertEquals("AAC", AudioTrackFormatter.detail(descriptor))
    }

    @Test
    fun `detail falls back to generic audio for unknown codec`() {
        val descriptor = AudioTrackDescriptor(
            label = null,
            codecs = "",
            channelCount = 2,
            sampleRate = 48000
        )

        assertEquals("音频 · 立体声 · 48kHz", AudioTrackFormatter.detail(descriptor))
    }
}
