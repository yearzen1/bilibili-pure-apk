package com.bilibili.pure.data.api

import okhttp3.Interceptor
import okhttp3.Response
import java.io.InterruptedIOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal object RetryPolicy {
    // 等待超过预算时交给调用方处理，不能提前重发。
    fun delayMs(method: String, status: Int, attempt: Int, header: String?, now: Long): Long? {
        if (method !in setOf("GET", "HEAD") || attempt !in 0..2 || status !in setOf(429, 412)) return null
        if (header == null) return (1L shl attempt) * if (status == 412) 2000L else 1000L
        val value = header.trim()
        value.toLongOrNull()?.let { return if (it in 0..30) it * 1000 else null }
        val position = java.text.ParsePosition(0)
        val date = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
            isLenient = false
        }.parse(value, position) ?: return null
        if (position.index != value.length) return null
        return (date.time - now).coerceAtLeast(0).takeIf { it <= 30_000 }
    }
}

internal class RetryInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var attempt = 0
        while (true) {
            val response = chain.proceed(request)
            var remaining = RetryPolicy.delayMs(
                request.method, response.code, attempt++, response.header("Retry-After"), System.currentTimeMillis()
            ) ?: return response
            response.close()
            while (remaining > 0) {
                if (chain.call().isCanceled()) throw InterruptedIOException("Canceled")
                val step = minOf(remaining, 200)
                try {
                    Thread.sleep(step)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException("Interrupted")
                }
                remaining -= step
            }
        }
    }
}
