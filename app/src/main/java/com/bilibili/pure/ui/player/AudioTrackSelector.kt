package com.bilibili.pure.ui.player

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride

data class AudioTrackChoice(
    val label: String,
    val detail: String,
    val selected: Boolean,
    val override: TrackSelectionOverride
)

object AudioTrackSelector {

    fun choices(player: Player): List<AudioTrackChoice> {
        val groups = player.currentTracks.groups.filter {
            it.type == C.TRACK_TYPE_AUDIO && it.isSupported
        }
        val total = groups.sumOf { group ->
            (0 until group.length).count { group.isTrackSupported(it) }
        }
        var index = 0
        val result = ArrayList<AudioTrackChoice>()
        for (group in groups) {
            for (trackIndex in 0 until group.length) {
                if (!group.isTrackSupported(trackIndex)) continue
                val format = group.getTrackFormat(trackIndex)
                val descriptor = AudioTrackDescriptor(
                    label = format.label,
                    codecs = format.codecs,
                    channelCount = format.channelCount,
                    sampleRate = format.sampleRate
                )
                result += AudioTrackChoice(
                    label = AudioTrackFormatter.label(descriptor, index, total),
                    detail = AudioTrackFormatter.detail(descriptor),
                    selected = group.isTrackSelected(trackIndex),
                    override = TrackSelectionOverride(group.mediaTrackGroup, trackIndex)
                )
                index++
            }
        }
        return result
    }

    fun select(player: Player, choice: AudioTrackChoice) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(choice.override)
            .build()
    }
}
