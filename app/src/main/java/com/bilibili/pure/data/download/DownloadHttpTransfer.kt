package com.bilibili.pure.data.download

import com.bilibili.pure.domain.model.DownloadInfo
import java.io.File
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request

internal suspend fun transferVideo(
    client: Call.Factory,
    info: DownloadInfo,
    url: String,
    file: File,
    startBytes: Long,
    onPlan: (TransferPlan) -> Unit,
    onProgress: (Long, Long, Long) -> Unit
) {
    val task = currentCoroutineContext()
    val requestBuilder = Request.Builder()
        .url(url)
        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
        .header("Referer", "https://www.bilibili.com/")

    if (startBytes > 0) {
        requestBuilder.header("Range", "bytes=$startBytes-")
    }

    var response = client.newCall(requestBuilder.build()).execute()
    if (startBytes > 0 && response.code == 416) {
        response.close()
        task.ensureActive()
        response = client.newCall(requestBuilder.removeHeader("Range").build()).execute()
    }
    response.use {
        val body = it.body ?: throw IOException("Empty response body")
        val plan = TransferPlan.fromResponse(
            if (it.request.header("Range") != null) startBytes else 0,
            it.code, it.header("Content-Range"), body.contentLength(), info.totalSize
        )
        // CDN 可能以 200 返回错误页。仅拒绝明确的文本和错误文档，兼容未标明类型的媒体。
        val type = it.header("Content-Type")?.toMediaTypeOrNull() ?: body.contentType()
        if (type != null && (type.type == "text" || type.subtype == "xhtml+xml" ||
                type.subtype == "json" || type.subtype.endsWith("+json"))
        ) {
            throw IOException("Unexpected document response for video transfer")
        }
        onPlan(plan)
        plan.write(file, body.byteStream()) { size, speed ->
            onProgress(size, plan.total, speed)
        }
    }
}
