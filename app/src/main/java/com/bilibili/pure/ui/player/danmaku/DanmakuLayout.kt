package com.bilibili.pure.ui.player.danmaku

data class DanmakuContentBox(
    val widthPx: Float,
    val heightPx: Float
)

/**
 * 弹幕轨道与时间窗口的纯几何逻辑，不依赖 Android，方便单元测试。
 */
object DanmakuLayout {

    const val SEGMENT_DURATION_MS = 360_000L
    const val SCROLL_DURATION_MS = 8_000L
    const val FIXED_DURATION_MS = 4_000L

    /**
     * 计算视频在容器内按 fit 模式显示时的实际内容区域。
     * 弹幕只绘制在内容区域内，不覆盖黑边。
     */
    fun contentBox(
        containerWidthPx: Float,
        containerHeightPx: Float,
        videoAspectRatio: Float
    ): DanmakuContentBox {
        if (containerWidthPx <= 0f || containerHeightPx <= 0f) {
            return DanmakuContentBox(0f, 0f)
        }
        val aspect = if (videoAspectRatio > 0.01f) videoAspectRatio else 16f / 9f
        return if (containerWidthPx / containerHeightPx > aspect) {
            DanmakuContentBox(containerHeightPx * aspect, containerHeightPx)
        } else {
            DanmakuContentBox(containerWidthPx, containerWidthPx / aspect)
        }
    }

    /** B 站弹幕接口的分段序号从 1 开始，每段 6 分钟。 */
    fun segmentIndex(positionMs: Long): Int =
        (positionMs.coerceAtLeast(0L) / SEGMENT_DURATION_MS).toInt() + 1

    /** 在线或本地播放只要拿到媒体地址，就应该挂载弹幕层。 */
    fun hasPlayableMedia(videoUrl: String?): Boolean = !videoUrl.isNullOrBlank()

    /** 在线视频看弹幕总数；本地下载看是否读到了弹幕分段。 */
    fun hasDanmakuAvailable(
        isOnline: Boolean,
        onlineDanmakuCount: Long,
        localSegmentCount: Int
    ): Boolean = if (isOnline) onlineDanmakuCount > 0L else localSegmentCount > 0

    /**
     * 返回第一条仍在 [positionMs - maxAgeMs, positionMs] 窗口内的弹幕下标。
     * 窗口右端的弹幕在 positionMs 时已经彻底移出屏幕，因此用 `<=` 跳过。
     */
    fun firstVisibleIndex(timesMs: LongArray, positionMs: Long, maxAgeMs: Long): Int {
        if (timesMs.isEmpty()) return 0
        val threshold = positionMs - maxAgeMs
        var low = 0
        var high = timesMs.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (timesMs[mid] <= threshold) {
                low = mid + 1
            } else {
                high = mid
            }
        }
        return low
    }

    /** 滚动弹幕在 [positionMs] 时的左边缘 x 坐标。 */
    fun scrollX(
        timeMs: Long,
        positionMs: Long,
        widthPx: Float,
        screenWidthPx: Float,
        durationMs: Long
    ): Float {
        if (durationMs <= 0L) return screenWidthPx
        val progress = ((positionMs - timeMs).toFloat() / durationMs).coerceIn(0f, 1f)
        return screenWidthPx - progress * (screenWidthPx + widthPx)
    }

    /**
     * 为按时间排序的滚动弹幕分配轨道。
     * 返回每条弹幕的轨道下标；没有可用轨道时返回 -1（该条丢弃）。
     */
    fun assignScrollLanes(
        timesMs: LongArray,
        widthsPx: FloatArray,
        laneCount: Int,
        screenWidthPx: Float,
        durationMs: Long,
        gapPx: Float
    ): IntArray {
        val result = IntArray(timesMs.size) { -1 }
        if (laneCount <= 0 || timesMs.isEmpty()) return result

        val laneLastTimes = LongArray(laneCount) { Long.MIN_VALUE }
        val laneLastWidths = FloatArray(laneCount)
        for (i in timesMs.indices) {
            val time = timesMs[i]
            val width = widthsPx.getOrElse(i) { 1f }.coerceAtLeast(1f)
            for (lane in 0 until laneCount) {
                val previousTime = laneLastTimes[lane]
                val canPlace = previousTime == Long.MIN_VALUE || canPlaceScroll(
                    previousTime = previousTime,
                    previousWidthPx = laneLastWidths[lane],
                    currentTimeMs = time,
                    currentWidthPx = width,
                    screenWidthPx = screenWidthPx,
                    durationMs = durationMs,
                    gapPx = gapPx
                )
                if (canPlace) {
                    result[i] = lane
                    laneLastTimes[lane] = time
                    laneLastWidths[lane] = width
                    break
                }
            }
        }
        return result
    }

    /**
     * 为顶部/底部固定弹幕分配轨道。
     * 同一条轨道在 [durationMs] 内只显示一条，避免重叠。
     */
    fun assignFixedLanes(
        timesMs: LongArray,
        laneCount: Int,
        durationMs: Long,
        gapMs: Long
    ): IntArray {
        val result = IntArray(timesMs.size) { -1 }
        if (laneCount <= 0 || timesMs.isEmpty()) return result

        val freeAt = LongArray(laneCount) { Long.MIN_VALUE }
        for (i in timesMs.indices) {
            val time = timesMs[i]
            for (lane in 0 until laneCount) {
                if (freeAt[lane] == Long.MIN_VALUE || time >= freeAt[lane]) {
                    result[i] = lane
                    freeAt[lane] = time + durationMs + gapMs
                    break
                }
            }
        }
        return result
    }

    private fun canPlaceScroll(
        previousTime: Long,
        previousWidthPx: Float,
        currentTimeMs: Long,
        currentWidthPx: Float,
        screenWidthPx: Float,
        durationMs: Long,
        gapPx: Float
    ): Boolean {
        if (durationMs <= 0L) return true
        val elapsed = currentTimeMs - previousTime
        if (elapsed >= durationMs) return true
        if (elapsed <= 0L) return false

        val previousSpeed = (screenWidthPx + previousWidthPx) / durationMs
        // 前一条的尾部必须已经完全进入屏幕，并留出 gap。
        if (previousSpeed * elapsed < previousWidthPx + gapPx) return false

        // 新弹幕更宽时速度更快，检查它是否会在前一条离场前追上。
        val currentSpeed = (screenWidthPx + currentWidthPx) / durationMs
        if (currentSpeed > previousSpeed) {
            val previousTailX = screenWidthPx - previousSpeed * elapsed + previousWidthPx
            val catchTimeMs = (screenWidthPx - previousTailX) / (currentSpeed - previousSpeed)
            if (catchTimeMs <= durationMs - elapsed) return false
        }
        return true
    }
}
