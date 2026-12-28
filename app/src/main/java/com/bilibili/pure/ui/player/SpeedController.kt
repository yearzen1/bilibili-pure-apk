package com.bilibili.pure.ui.player

import androidx.compose.runtime.*
import androidx.media3.common.Player

class SpeedController(private val player: Player) {
    var effectiveSpeed by mutableStateOf(1.0f)
        private set
    var isOverrideActive by mutableStateOf(false)
        private set

    var baseSpeed by mutableFloatStateOf(1.0f)
        private set

    fun setBase(speed: Float) {
        baseSpeed = speed
        if (!isOverrideActive) {
            effectiveSpeed = speed
            player.setPlaybackSpeed(speed)
        }
    }

    fun startOverride(speed: Float = 2.0f) {
        isOverrideActive = true
        effectiveSpeed = speed
        player.setPlaybackSpeed(speed)
    }

    fun stopOverride() {
        isOverrideActive = false
        effectiveSpeed = baseSpeed
        player.setPlaybackSpeed(baseSpeed)
    }
}
