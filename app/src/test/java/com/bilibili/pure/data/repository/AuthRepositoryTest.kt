package com.bilibili.pure.data.repository

import com.bilibili.pure.data.api.PassportApi
import kotlinx.coroutines.runBlocking
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthRepositoryTest {
    @Test fun finalSmsFormPreservesAllDigits() = runBlocking {
        val submitted = mutableListOf<String>()
        // 应用拦截器直接返回模拟响应，不调用 proceed，也不会解析域名。
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val form = request.body as FormBody
            val index = (0 until form.size).single { form.name(it) == "code" }
            submitted += form.encodedValue(index)
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .addHeader("Set-Cookie", "SESSDATA=fake; Path=/")
                .addHeader("Set-Cookie", "bili_jct=fake; Path=/")
                .addHeader("Set-Cookie", "DedeUserID=1; Path=/")
                .body("""{"code":0}""".toResponseBody())
                .build()
        }.build()
        val repository = AuthRepository(PassportApi.create(client), client)
        val codes = listOf("012345", "000123", "123456")
        codes.forEach { code ->
            repository.smsLoginRaw("00000000000", code, "fake").getOrThrow()
        }
        assertEquals(codes, submitted)
    }
}
