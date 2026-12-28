package com.bilibili.pure.ui.player

import org.junit.Assert.*
import org.junit.Test

class PlaybackAccessTest {
    private var wifi = false
    private var wifiOnly = true
    private var playing = false
    private val play = { playing = true }
    private val pause = { playing = false }

    private fun access(approved: Boolean = false, local: Boolean = false) =
        PlaybackAccess(local, approved, { wifiOnly }, { wifi })

    @Test fun mobileEntryRequiresExplicitConsentAndCancellationDoesNotGrantIt() {
        val access = access()
        access.request(play)
        assertTrue(access.confirmationPending)
        assertTrue(access.blocked)
        assertFalse(playing)
        access.cancel()
        assertFalse(access.confirmationPending)
        access.request(play)
        assertFalse(playing)
        access.confirm()
        assertTrue(playing)
        assertFalse(access.blocked)
    }

    @Test fun entryConsentExpiresAfterReturningToWifi() {
        val access = access(approved = true)
        access.request(play)
        assertTrue(playing)
        wifi = true
        access.networkChanged(playing, pause, play)
        wifi = false
        access.networkChanged(playing, pause, play)
        assertTrue(access.blocked)
        assertFalse(playing)
        wifi = true
        access.networkChanged(playing, pause, play)
        assertTrue(playing)
    }

    @Test fun pauseBeforeNetworkLossRequiresConsentEvenBeforeNetworkCallback() {
        wifi = true
        val access = access()
        playing = true
        access.toggle(playing, pause, play)
        assertFalse(playing)
        wifi = false
        access.toggle(playing, pause, play)
        assertTrue(access.confirmationPending)
        assertFalse(playing)
        access.cancel()
        access.networkChanged(playing, pause, play)
        wifi = true
        access.networkChanged(playing, pause, play)
        assertFalse(playing)
    }

    @Test fun delayedWifiRestorationStillExpiresOldMobileApproval() {
        val access = access(approved = true)
        access.request(play)
        assertTrue(playing)
        // 回调到达时 WiFi 再次断开，旧移动网络授权不能复用。
        access.networkChanged(playing, pause, play, wifiRestored = true)
        assertTrue(access.blocked)
        assertFalse(playing)
    }

    @Test fun approvedResumeThenManualPauseDoesNotAutoResumeOnWifi() {
        wifi = true
        val access = access()
        playing = true
        wifi = false
        access.networkChanged(playing, pause, play)
        access.toggle(playing, pause, play)
        access.confirm()
        assertTrue(playing)
        access.toggle(playing, pause, play)
        wifi = true
        access.networkChanged(playing, pause, play)
        assertFalse(playing)
    }

    @Test fun localAndUnrestrictedPlaybackRemainAvailableOffline() {
        val local = access(local = true)
        local.request(play)
        local.networkChanged(playing, pause, play)
        assertTrue(playing)
        playing = false
        val online = access()
        wifiOnly = false
        online.request(play)
        online.networkChanged(playing, pause, play)
        assertTrue(playing)
    }
}
