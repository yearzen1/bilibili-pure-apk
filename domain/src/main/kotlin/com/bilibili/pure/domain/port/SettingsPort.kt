package com.bilibili.pure.domain.port

import kotlinx.coroutines.flow.SharedFlow

enum class DoubleTapMode { ZONES, PLAY_PAUSE, SEEK }

data class FabPosition(val leftHanded: Boolean, val centered: Boolean)

interface SettingsPort {
    companion object {
        const val MIN_DANMAKU_TEXT_SCALE = 0.6f
        const val MAX_DANMAKU_TEXT_SCALE = 3f
    }

    var danmakuEnabled: Boolean
    var danmakuOpacity: Float
    var danmakuTextScale: Float
    var danmakuAreaRatio: Float
    var danmakuHintShown: Boolean
    var keepScreenOnWhilePlaying: Boolean
    var themeMode: Int
    var fabPosition: FabPosition
    var doubleTapMode: DoubleTapMode
    var wifiOnlyPlayback: Boolean
    var wifiOnlyDownload: Boolean
    var updatePromptedTag: String
}

interface WifiPort {
    val wifiLost: SharedFlow<Unit>
    val wifiRestored: SharedFlow<Unit>
    fun isConnected(): Boolean
}
