package com.bilibili.pure.data.local

import android.content.SharedPreferences
import android.webkit.CookieManager
import com.bilibili.pure.domain.port.SessionPort

/** 每次登录产生新的对象身份，旧请求即便属于同一账号也不能提交到新会话。 */
class LoginSession private constructor(val uid: String, val csrf: String, val cookies: String) {
    companion object {
        fun create(token: String?, csrf: String?, uid: String?): LoginSession? {
            if (token.isNullOrBlank() || csrf.isNullOrBlank() || uid.isNullOrBlank()) return null
            return LoginSession(uid, csrf, "SESSDATA=$token; bili_jct=$csrf; DedeUserID=$uid")
        }
    }
}

class SessionStore(private val prefs: SharedPreferences) : SessionPort {
    override val uid: String? get() = current?.uid

    @Volatile
    var current: LoginSession? = LoginSession.create(
        prefs.getString("sessdata", null), prefs.getString("bili_jct", null), prefs.getString("dede_userid", null)
    )
        private set

    @Synchronized
    override fun login(cookies: Map<String, String?>): Boolean {
        val token = cookies["SESSDATA"]
        val session = LoginSession.create(token, cookies["bili_jct"], cookies["DedeUserID"]) ?: return false
        val editor = prefs.edit()
        if (current?.uid != session.uid) editor.remove(PendingReportManager.KEY)
        editor.putString("sessdata", token)
            .putString("bili_jct", session.csrf)
            .putString("dede_userid", session.uid)
            .apply()
        current = session
        return true
    }

    @Synchronized
    override fun logout() {
        current = null
        prefs.edit().remove("sessdata").remove("bili_jct").remove("dede_userid")
            .remove(PendingReportManager.KEY).apply()
        CookieManager.getInstance().apply {
            removeAllCookies(null)
            flush()
        }
    }
}
