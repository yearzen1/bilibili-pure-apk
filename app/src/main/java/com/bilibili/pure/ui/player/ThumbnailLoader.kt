package com.bilibili.pure.ui.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.util.Log
import android.util.LruCache
import com.bilibili.pure.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request

/**
 * 进度条缩略图的下载与按需解码。
 *
 * 一张雪碧图可能有 4800x2700（整张解码约 26MB），而预览卡片只需要其中一块
 * 480x270（约 0.26MB）。因此这里缓存**压缩后的整图字节**，再用
 * [BitmapRegionDecoder] 只解出当前帧对应的那一块：
 *
 * - 字节缓存：最多 [SHEET_CACHE_SIZE] 张压缩图，远小于解码后的位图；
 * - 块缓存：最近 [TILE_CACHE_SIZE] 个缩略图，拖动进度条时来回切换不重复解码。
 */
internal class ThumbnailLoader(private val source: ThumbnailSheetSource) {
    private companion object {
        const val SHEET_CACHE_SIZE = 4
        const val TILE_CACHE_SIZE = 24
        const val MAX_FALLBACK_WIDTH_PX = 1600
    }

    private val sheetCache = LruCache<String, ByteArray>(SHEET_CACHE_SIZE)
    private val tileCache = object : LruCache<String, Bitmap>(TILE_CACHE_SIZE) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    /** 同一张雪碧图重复创建 decoder 要重新解析 JPEG（数百毫秒），这里按 URL 缓存。 */
    private val decoderCache = object : LruCache<String, BitmapRegionDecoder>(2) {
        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: BitmapRegionDecoder,
            newValue: BitmapRegionDecoder?
        ) {
            if (evicted) runCatching { oldValue.recycle() }
        }
    }

    /** [BitmapRegionDecoder] 非线程安全，且拖动时解码会并发触发，这里串行化。 */
    private val decodeMutex = Mutex()

    /**
     * 取 [frameIndex] 对应的缩略图块；失败返回 null。
     *
     * [cols]/[rows]/[tileWidth]/[tileHeight] 为接口返回的雪碧图网格参数。
     */
    suspend fun loadTile(
        url: String,
        frameIndex: Int,
        cols: Int,
        rows: Int,
        tileWidth: Int,
        tileHeight: Int
    ): Bitmap? {
        if (url.isBlank() || cols <= 0 || rows <= 0 || tileWidth <= 0 || tileHeight <= 0) return null
        val safeFrame = frameIndex.coerceAtLeast(0)
        val key = "$url|$safeFrame"
        tileCache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            runCatching {
                val bytes = fetchSheet(url) ?: return@withContext null
                val slice = tileSliceFor(
                    frameIndex = safeFrame,
                    cols = cols,
                    rows = rows,
                    tileWidth = tileWidth,
                    tileHeight = tileHeight,
                    bitmapWidth = cols * tileWidth,
                    bitmapHeight = rows * tileHeight
                )
                val bitmap = decodeRegion(url, bytes, slice) ?: decodeAndCrop(bytes, slice)
                bitmap?.also { tileCache.put(key, it) }
            }.onFailure { e ->
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) Log.w("BiliPure", "ThumbnailLoader: ${e.javaClass.simpleName}")
            }.getOrNull()
        }
    }

    /** 预热某张雪碧图的压缩字节，避免第一次拖动时等待下载。 */
    suspend fun prefetchSheet(url: String) {
        if (url.isBlank()) return
        if (sheetCache.get(url) != null) return
        withContext(Dispatchers.IO) {
            runCatching { fetchSheet(url) }.onFailure { if (it is CancellationException) throw it }
        }
    }

    private fun fetchSheet(url: String): ByteArray? {
        sheetCache.get(url)?.let { return it }
        return source.fetch(url)?.also { sheetCache.put(url, it) }
    }

    /** 只解码目标区域，内存开销约为 480x270x2 字节。 */
    private suspend fun decodeRegion(url: String, bytes: ByteArray, slice: TileSlice): Bitmap? =
        decodeMutex.withLock {
            val decoder = decoderCache.get(url) ?: run {
                val created = try {
                    BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
                } catch (_: Exception) {
                    null
                } ?: return@withLock null
                decoderCache.put(url, created)
                created
            }
            try {
                val options = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                decoder.decodeRegion(
                    Rect(
                        slice.srcLeft,
                        slice.srcTop,
                        slice.srcLeft + slice.srcWidth,
                        slice.srcTop + slice.srcHeight
                    ),
                    options
                )
            } catch (_: Exception) {
                // decoder 可能已被回收或数据异常，丢掉缓存下次重建。
                decoderCache.remove(url)
                runCatching { decoder.recycle() }
                null
            }
        }

    /** 区域解码不可用时的兜底：降采样解整图再裁切。 */
    private fun decodeAndCrop(bytes: ByteArray, slice: TileSlice): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= MAX_FALLBACK_WIDTH_PX) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val scaleX = full.width.toFloat() / bounds.outWidth.coerceAtLeast(1)
        val scaleY = full.height.toFloat() / bounds.outHeight.coerceAtLeast(1)
        val left = (slice.srcLeft * scaleX).toInt().coerceIn(0, (full.width - 1).coerceAtLeast(0))
        val top = (slice.srcTop * scaleY).toInt().coerceIn(0, (full.height - 1).coerceAtLeast(0))
        val width = (slice.srcWidth * scaleX).toInt().coerceIn(1, (full.width - left).coerceAtLeast(1))
        val height = (slice.srcHeight * scaleY).toInt().coerceIn(1, (full.height - top).coerceAtLeast(1))
        return runCatching { Bitmap.createBitmap(full, left, top, width, height) }
            .onSuccess { if (it !== full) full.recycle() }
            .getOrNull()
    }
}

/** 与视频使用同一个注入的连接工厂；状态错误时不缓存响应正文。 */
internal class ThumbnailSheetSource(private val client: Call.Factory) {
    fun fetch(url: String): ByteArray? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", "https://www.bilibili.com/")
            .build()
        return client.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.bytes() else null
        }
    }

    private companion object {
        const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}
