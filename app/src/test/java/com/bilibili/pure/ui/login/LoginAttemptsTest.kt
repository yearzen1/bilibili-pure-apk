package com.bilibili.pure.ui.login

import com.bilibili.pure.domain.auth.LoginAttempts
import com.bilibili.pure.domain.port.SessionPort
import org.junit.Assert.*
import org.junit.Test

class LoginAttemptsTest {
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
