package com.bilibili.pure.data.local

import com.bilibili.pure.data.repository.requestResult
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ProgressSyncTest {
    private val first = LoginSession.create("one", "csrf", "1")!!

    @Test fun lateFailureAfterReloginIsIgnored() = runBlocking {
        var current = first
        val sync = ProgressSync({ current }, { emptyList() }, { _, _, _ -> fail() }, { _, _ -> fail() }) { _, _, _, _ ->
            current = LoginSession.create("two", "csrf", "1")!!
            false
        }
        sync.report(1, 2, 3)
    }

    @Test fun logoutStopsFlushBeforeNextEntry() = runBlocking {
        var current: LoginSession? = first
        val entries = listOf(PendingReportEntry(1, 2, 10, 1), PendingReportEntry(2, 3, 20, 2))
        val sync = ProgressSync({ current }, { entries }, { _, _, _ -> fail() }, { _, _ -> fail() }) { _, _, _, seconds ->
            assertEquals(20L, seconds)
            current = null
            true
        }
        sync.flush()
        assertNull(current)
    }

    @Test fun olderSuccessCannotRemoveNewerFailure() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val started = mutableListOf<Long>()
        var queued: Long? = 1
        val sync = ProgressSync({ first }, { listOf(PendingReportEntry(1, 2, 1, 1)) },
            { _, _, seconds -> queued = seconds }, { _, _ -> queued = null }) { _, _, _, seconds ->
            started.add(seconds)
            if (seconds == 1L) release.await()
            seconds == 1L
        }
        coroutineScope {
            launch(start = CoroutineStart.UNDISPATCHED) { sync.flush() }
            launch(start = CoroutineStart.UNDISPATCHED) { sync.report(1, 2, 2) }
            assertEquals(listOf(1L), started)
            release.complete(Unit)
        }
        assertEquals(listOf(1L, 2L), started)
        assertEquals(2L, queued)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotAnApiFailure() {
        requestResult<Unit> { throw CancellationException() }
    }
}
