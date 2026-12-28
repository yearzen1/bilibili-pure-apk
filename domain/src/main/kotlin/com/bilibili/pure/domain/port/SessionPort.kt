package com.bilibili.pure.domain.port

interface SessionPort {
    val uid: String?
    fun login(cookies: Map<String, String?>): Boolean
    fun logout()
}
