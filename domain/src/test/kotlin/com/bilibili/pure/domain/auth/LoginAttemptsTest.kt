package com.bilibili.pure.domain.auth

import com.bilibili.pure.domain.port.SessionPort
import org.junit.Assert.*
import org.junit.Test

class LoginAttemptsTest {
    @Test fun qrCallbackOnlyDecodesSelectedCookieValuesOnce() {
        val cookies = qrLoginCookies(
            "?SESSDATA=a%26b%3Dc%252B&bili_jct=fake&ignored=1&bili_jct=other#DedeUserID=42"
        )
        assertEquals(setOf("SESSDATA", "bili_jct", "DedeUserID"), cookies.keys)
        assertEquals("a&b=c%2B", cookies["SESSDATA"])
        assertEquals("fake", cookies["bili_jct"])
        assertNull(cookies["DedeUserID"])
    }

    private val sessions = object : SessionPort {
        override var uid: String? = null
        override fun logout() { uid = null }
        override fun login(cookies: Map<String, String?>): Boolean {
            uid = cookies["DedeUserID"]
            return uid != null
        }
    }

    @Test fun staleAttemptsAndDuplicateSuccessCannotReplaceTheSession() {
        val login = LoginAttempts(sessions)
        val first = login.current
        login.invalidate()
        assertFalse(login.commit(first, mapOf("DedeUserID" to "old")))
        assertNull(sessions.uid)
        val next = login.current
        assertTrue(login.commit(next, mapOf("DedeUserID" to "new")))
        assertFalse(login.commit(next, mapOf("DedeUserID" to "other")))
        assertEquals("new", sessions.uid)
    }
}
