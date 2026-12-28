package com.bilibili.pure.domain.auth

import com.bilibili.pure.domain.port.SessionPort
import java.net.URI
import java.net.URLDecoder

/** 先按原始查询串取值，避免凭证内编码后的 & 和 = 被当作参数分隔符。 */
fun qrLoginCookies(url: String): Map<String, String?> {
    val fields = URI(url).rawQuery.orEmpty().split('&')
    return listOf("SESSDATA", "bili_jct", "DedeUserID").associateWith { name ->
        fields.firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.let { URLDecoder.decode(it, "UTF-8") }
    }
}

/** 单次登录页面内串行调用。切换方式和返回都使旧请求失效。 */
class LoginAttempts(private val sessions: SessionPort) {
    var current: Long = 0
        private set
    private var completed = false

    fun invalidate() {
        current++
    }

    fun commit(attempt: Long, cookies: Map<String, String?>): Boolean {
        if (attempt != current || completed) return false
        check(sessions.login(cookies)) { "未获取到登录凭证" }
        completed = true
        return true
    }
}
