package com.bilibili.pure.data.player

import android.content.SharedPreferences
import com.bilibili.pure.data.local.PlaybackProgressManager
import com.bilibili.pure.data.local.SubtitlePreference
import com.bilibili.pure.data.local.SubtitlePreferenceManager
import com.bilibili.pure.domain.player.PlaybackPreferencesPort
import com.bilibili.pure.domain.player.SubtitleSettings

class PlaybackPreferencesAdapter(
    prefs: SharedPreferences,
    private val flushProgress: () -> Unit,
    private val reportProgress: (Long, Long, Long) -> Unit
) : PlaybackPreferencesPort {
    private val progress = PlaybackProgressManager(prefs)
    private val subtitles = SubtitlePreferenceManager(prefs)

    override fun flush() = flushProgress()

    override fun lastCid(aid: Long): Long? = progress.lastCid(aid)

    override fun resumeMs(aid: Long, cid: Long): Long = (progress.load(aid, cid) ?: 0L) * 1000L

    override fun report(aid: Long, cid: Long, seconds: Long, duration: Long) {
        if (duration > 0) progress.save(aid, cid, seconds, duration)
        reportProgress(aid, cid, seconds)
    }

    override fun subtitles(aid: Long, cid: Long): SubtitleSettings? =
        subtitles.load(aid, cid)?.let { SubtitleSettings(it.lan, it.enabled, it.offsetX, it.offsetY) }

    override fun saveSubtitles(aid: Long, cid: Long, settings: SubtitleSettings) {
        subtitles.save(aid, cid, SubtitlePreference(
            settings.lan, settings.enabled, settings.offsetX, settings.offsetY
        ))
    }
}
