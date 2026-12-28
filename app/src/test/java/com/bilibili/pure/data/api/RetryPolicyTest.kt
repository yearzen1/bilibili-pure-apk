package com.bilibili.pure.data.api

import org.junit.Assert.*
import org.junit.Test

class RetryPolicyTest {
    @Test fun respectSecondsAndDates() {
        assertEquals(30_000L, RetryPolicy.delayMs("GET", 429, 0, "30", 0))
        assertEquals(2000L, RetryPolicy.delayMs("GET", 429, 0, "Thu, 01 Jan 1970 00:00:03 GMT", 1000))
        assertEquals(4000L, RetryPolicy.delayMs("GET", 412, 1, null, 0))
    }

    @Test fun neverReplayWritesOrExceedBudget() {
        assertNull(RetryPolicy.delayMs("POST", 429, 0, "1", 0))
        assertNull(RetryPolicy.delayMs("GET", 429, 3, "1", 0))
        assertNull(RetryPolicy.delayMs("GET", 429, 0, "60", 0))
        assertNull(RetryPolicy.delayMs("GET", 429, 0, "-1", 0))
        assertNull(RetryPolicy.delayMs("GET", 404, 0, null, 0))
    }
}
