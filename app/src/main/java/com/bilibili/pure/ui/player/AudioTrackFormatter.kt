package com.bilibili.pure.ui.player

import java.util.Locale

/**
 * 音频轨道展示需要的原始字段，和 Media3 解耦，方便单测。
 */
data class AudioTrackDescriptor(
    val label: String?,
    val codecs: String?,
    val channelCount: Int,
    val sampleRate: Int
)

object AudioTrackFormatter {

    fun label(descriptor: AudioTrackDescriptor, index: Int, total: Int): String {
        val explicit = descriptor.label?.trim().orEmpty()
        if (explicit.isNotEmpty()) return explicit
        return if (total <= 1) "默认音轨" else "音轨 ${index + 1}"
    }

    fun detail(descriptor: AudioTrackDescriptor): String {
        val parts = mutableListOf<String>()
        parts += codecName(descriptor.codecs)
        when (descriptor.channelCount) {
            1 -> parts += "单声道"
            2 -> parts += "立体声"
            in 3..Int.MAX_VALUE -> parts += "${descriptor.channelCount} 声道"
        }
        if (descriptor.sampleRate > 0) {
            parts += sampleRate(descriptor.sampleRate)
        }
        return parts.joinToString(" · ")
    }

    private fun codecName(codecs: String?): String {
        val raw = codecs?.trim().orEmpty()
        if (raw.isEmpty()) return "音频"
        val lower = raw.lowercase(Locale.US)
        return when {
            lower.startsWith("mp4a") -> "AAC"
            lower.startsWith("opus") -> "Opus"
            lower.startsWith("flac") -> "FLAC"
            lower.startsWith("ac-3") || lower.startsWith("ec-3") || lower.contains("dolby") -> "Dolby"
            lower.startsWith("mp3") -> "MP3"
            else -> raw.substringBefore('.').uppercase(Locale.US)
        }
    }

    private fun sampleRate(rate: Int): String {
        val khz = rate / 1000f
        return if (khz % 1f == 0f) {
            "${khz.toInt()}kHz"
        } else {
            String.format(Locale.US, "%.1fkHz", khz)
        }
    }
}
