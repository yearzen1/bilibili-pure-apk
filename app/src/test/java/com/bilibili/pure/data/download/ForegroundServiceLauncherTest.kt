package com.bilibili.pure.data.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundServiceLauncherTest {

    @Test
    fun ensureStartedStartsServiceOnlyOnceUntilMarkedStopped() {
        var starts = 0
        val launcher = ForegroundServiceLauncher(
            start = { starts++ },
            onError = {}
        )

        assertTrue(launcher.ensureStarted())
        assertTrue(launcher.ensureStarted())
        assertEquals(1, starts)

        launcher.markStopped()
        assertTrue(launcher.ensureStarted())
        assertEquals(2, starts)
    }

    @Test
    fun ensureStartedSwallowsBackgroundStartFailureAndAllowsRetry() {
        var starts = 0
        var errors = 0
        val launcher = ForegroundServiceLauncher(
            start = {
                starts++
                if (starts == 1) {
                    throw IllegalStateException("startForegroundService() not allowed")
                }
            },
            onError = { errors++ }
        )

        assertFalse(launcher.ensureStarted())
        assertEquals(1, errors)

        assertTrue(launcher.ensureStarted())
        assertEquals(2, starts)
        assertEquals(1, errors)
    }
}
