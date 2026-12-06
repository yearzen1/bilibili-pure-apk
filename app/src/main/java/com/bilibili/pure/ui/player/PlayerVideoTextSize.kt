package com.bilibili.pure.ui.player

/**
 * 视频覆盖层文字大小统一按播放器内容高度计算，
 * 避免同一视频在手机 / 模拟器上因 density 不同而一大一小。
 */
object PlayerVideoTextSize {

    const val SUBTITLE_RATIO = 0.026f
    const val DANMAKU_RATIO = 0.024f

    const val MIN_SUBTITLE_PX = 24f
    const val MAX_SUBTITLE_PX = 40f
    const val MIN_DANMAKU_PX = 20f
    const val MAX_DANMAKU_PX = 36f

    fun subtitlePx(contentHeightPx: Float): Float =
        (contentHeightPx * SUBTITLE_RATIO).coerceIn(MIN_SUBTITLE_PX, MAX_SUBTITLE_PX)

    fun danmakuBasePx(contentHeightPx: Float): Float =
        (contentHeightPx * DANMAKU_RATIO).coerceIn(MIN_DANMAKU_PX, MAX_DANMAKU_PX)

    /** 将目标像素字号换算成 Compose sp，抵消 density 与系统 fontScale 的二次放大。 */
    fun spForPx(px: Float, density: Float, fontScale: Float): Float {
        val scale = density * fontScale
        return if (scale > 0f) px / scale else 0f
    }
}
