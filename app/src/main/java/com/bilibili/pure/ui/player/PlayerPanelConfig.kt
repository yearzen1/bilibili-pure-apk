package com.bilibili.pure.ui.player

import com.bilibili.pure.domain.port.SettingsPort
import java.util.Locale
import kotlin.math.roundToInt

enum class PlayerPanelType {
    SETTINGS,
    DOUBLE_TAP,
    PAGES,
    QUALITY,
    SPEED,
    SUBTITLE,
    AUDIO,
    DANMAKU
}

object PlayerPanelConfig {
    fun previousPanel(root: PlayerPanelType, page: PlayerPanelType): PlayerPanelType? =
        root.takeUnless { it == page }

    fun qualityLabelScale(width: Int, height: Int, maxWidth: Int, maxHeight: Int): Float =
        minOf(1f, maxWidth.toFloat() / width.coerceAtLeast(1), maxHeight.toFloat() / height.coerceAtLeast(1))

    val SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)

    val DANMAKU_AREAS = listOf(
        0.25f to "1/4",
        0.5f to "1/2",
        0.75f to "3/4",
        1f to "全屏"
    )

    const val DEFAULT_DANMAKU_AREA = 0.5f
    const val DEFAULT_DANMAKU_OPACITY = 1f
    const val DEFAULT_DANMAKU_TEXT_SCALE = 1f
    val DANMAKU_TEXT_STEPS =
        ((SettingsPort.MAX_DANMAKU_TEXT_SCALE - SettingsPort.MIN_DANMAKU_TEXT_SCALE) / 0.05f).roundToInt() - 1

    fun formatSpeed(speed: Float): String {
        val rounded = kotlin.math.round(speed * 100f) / 100f
        return when {
            rounded % 1f == 0f -> String.format(Locale.US, "%.1fx", rounded)
            (rounded * 10f) % 1f == 0f -> String.format(Locale.US, "%.1fx", rounded)
            else -> String.format(Locale.US, "%.2fx", rounded)
        }
    }

    fun clampDanmakuTextScale(value: Float): Float =
        value.coerceIn(SettingsPort.MIN_DANMAKU_TEXT_SCALE, SettingsPort.MAX_DANMAKU_TEXT_SCALE)

    fun formatDanmakuTextScale(value: Float): String =
        "${(value * 100f).roundToInt()}%"
}
