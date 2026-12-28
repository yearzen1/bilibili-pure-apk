package com.bilibili.pure.data.api

import okhttp3.Interceptor
import okhttp3.Response

/** 应用拦截器只执行一次，网络拦截器在重定向后的每一跳都要检查。 */
internal object SessionCookieBoundary : Interceptor {
    private val hosts = setOf("api.bilibili.com", "passport.bilibili.com")

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        val allowed = url.isHttps && url.port == 443 && url.host in hosts
        return chain.proceed(
            if (allowed || request.header("Cookie") == null) request
            else request.newBuilder().removeHeader("Cookie").build()
        )
    }
}
