package com.bilibili.pure.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bilibili.pure.domain.player.needsPlaybackConfirmation

/** 播放页持有本次移动网络授权。按钮、双击和重试都在执行时重新检查网络。 */
internal class PlaybackAccess(
    private val local: Boolean,
    mobilePlaybackApproved: Boolean,
    private val wifiOnly: () -> Boolean,
    private val connected: () -> Boolean
) {
    var isWifi by mutableStateOf(connected())
        private set
    private var approved by mutableStateOf(mobilePlaybackApproved && !isWifi)
    private var pending by mutableStateOf<(() -> Unit)?>(null)
    private var pausedByWifi = false

    val confirmationPending: Boolean get() = pending != null
    val blocked: Boolean get() = needsPlaybackConfirmation(wifiOnly(), local, isWifi, approved)

    fun refresh() {
        isWifi = connected()
        if (isWifi) approved = false
    }

    fun request(action: () -> Unit) {
        refresh()
        if (blocked) pending = action else action()
    }

    fun toggle(playWhenReady: Boolean, pause: () -> Unit, play: () -> Unit) {
        if (playWhenReady) {
            pausedByWifi = false
            pause()
        } else {
            request {
                pausedByWifi = false
                play()
            }
        }
    }

    fun confirm() {
        val action = pending ?: return
        pending = null
        refresh()
        approved = !isWifi
        action()
    }

    fun cancel() {
        pending = null
    }

    fun networkChanged(
        playWhenReady: Boolean,
        pause: () -> Unit,
        play: () -> Unit,
        wifiRestored: Boolean = false
    ) {
        if (wifiRestored) approved = false
        refresh()
        if (blocked) {
            if (playWhenReady) {
                pausedByWifi = true
                pause()
            }
            return
        }
        // 恢复 WiFi 后不再需要对话框，继续尚未取消的操作。
        val action = pending
        pending = null
        action?.invoke()
        if (pausedByWifi) {
            pausedByWifi = false
            play()
        }
    }
}
