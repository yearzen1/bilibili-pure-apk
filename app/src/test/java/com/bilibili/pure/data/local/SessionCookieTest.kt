package com.bilibili.pure.data.local

import com.bilibili.pure.data.repository.parseLoginCookies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionCookieTest {
    @Test
    fun parsesDedeUserIdFromCookieString() {
        val cookies = "SESSDATA=abc; bili_jct=def; DedeUserID=1234567890"

        assertEquals(1234567890L, sessionUid(cookies))
    }

    @Test
    fun parsesDedeUserIdWithoutSpaces() {
        val cookies = "DedeUserID=987654321;SESSDATA=abc;bili_jct=def"

        assertEquals(987654321L, sessionUid(cookies))
    }

    @Test
    fun returnsNullWhenDedeUserIdMissing() {
        assertNull(sessionUid("SESSDATA=abc; bili_jct=def"))
    }

    @Test
    fun returnsNullWhenDedeUserIdIsNotNumeric() {
        assertNull(sessionUid("DedeUserID=abc; SESSDATA=x; bili_jct=csrf"))
    }

    @Test
    fun returnsNullForEmptyCookies() {
        assertNull(sessionUid(""))
    }

    private fun sessionUid(cookies: String): Long? {
        val fields = parseLoginCookies(cookies.split(';'))
        return LoginSession.create(fields["SESSDATA"], fields["bili_jct"], fields["DedeUserID"])?.uid?.toLongOrNull()
    }
}
