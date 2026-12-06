package com.bilibili.pure.ui.player

import java.util.Locale

enum class PlayerPanelType {
    QUALITY,
    SPEED,
    SUBTITLE,
    AUDIO,
    DANMAKU
}

object PlayerPanelConfig {

    val SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)

    val DANMAKU_AREAS = listOf(
        0.25f to "1/4",
        0.5f to "1/2",
        0.75f to "3/4",
        1f to "全屏"
    )

    val DANMAKU_FONT_SCALES = listOf(
        0.8f to "小",
        1f to "标准",
        1.2f to "大"
    )

    const val DEFAULT_DANMAKU_AREA = 0.5f
    const val DEFAULT_DANMAKU_OPACITY = 1f
    const val DEFAULT_DANMAKU_TEXT_SCALE = 1f

    fun formatSpeed(speed: Float): String {
        val rounded = kotlin.math.round(speed * 100f) / 100f
        return when {
            rounded % 1f == 0f -> String.format(Locale.US, "%.1fx", rounded)
            (rounded * 10f) % 1f == 0f -> String.format(Locale.US, "%.1fx", rounded)
            else -> String.format(Locale.US, "%.2fx", rounded)
        }
    }
}
