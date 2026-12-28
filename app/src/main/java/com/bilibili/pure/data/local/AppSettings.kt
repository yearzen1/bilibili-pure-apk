package com.bilibili.pure.data.local

import com.bilibili.pure.domain.port.FabPosition

import android.content.Context
import com.bilibili.pure.domain.port.SettingsPort
import com.bilibili.pure.domain.port.DoubleTapMode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class AppSettings(context: Context) : SettingsPort {
    private companion object {
        const val PREFS_NAME = "bili_settings"
        const val KEY_WIFI_ONLY_PLAYBACK = "wifi_only_playback"
        const val KEY_WIFI_ONLY_DOWNLOAD = "wifi_only_download"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_LEFT_HANDED_FAB = "left_handed_fab"
        const val KEY_CENTERED_FAB = "centered_fab"
        const val KEY_DOUBLE_TAP_MODE = "double_tap_mode"
        const val KEY_UPDATE_PROMPTED_TAG = "update_prompted_tag"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on_while_playing"
        const val KEY_DANMAKU_ENABLED = "danmaku_enabled"
        const val KEY_DANMAKU_OPACITY = "danmaku_opacity"
        const val KEY_DANMAKU_TEXT_SCALE = "danmaku_text_scale"
        const val KEY_DANMAKU_AREA_RATIO = "danmaku_area_ratio"
        const val KEY_DANMAKU_HINT_SHOWN = "danmaku_hint_shown"

    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var themeModeState by mutableIntStateOf(0)
    private var doubleTapState by mutableStateOf(
        prefs.getString(KEY_DOUBLE_TAP_MODE, null).let { saved ->
            DoubleTapMode.values().firstOrNull { it.name == saved } ?: DoubleTapMode.ZONES
        }
    )

    override var doubleTapMode: DoubleTapMode
        get() = doubleTapState
        set(value) {
            doubleTapState = value
            prefs.edit().putString(KEY_DOUBLE_TAP_MODE, value.name).apply()
        }

    private var fabState by mutableStateOf(
        FabPosition(
            leftHanded = prefs.getBoolean(KEY_LEFT_HANDED_FAB, false),
            centered = prefs.getBoolean(KEY_CENTERED_FAB, false)
        )
    )

    override var fabPosition: FabPosition
        get() = fabState
        set(value) {
            fabState = value
            prefs.edit()
                .putBoolean(KEY_LEFT_HANDED_FAB, value.leftHanded)
                .putBoolean(KEY_CENTERED_FAB, value.centered)
                .apply()
        }

    private var keepScreenOnState by mutableStateOf(false)

    private var danmakuEnabledState by mutableStateOf(true)
    private var danmakuOpacityState by mutableFloatStateOf(1f)
    private var danmakuTextScaleState by mutableFloatStateOf(1f)
    private var danmakuAreaRatioState by mutableFloatStateOf(0.5f)
    private var danmakuHintShownState by mutableStateOf(false)

    init {
        if (!prefs.contains(KEY_WIFI_ONLY_PLAYBACK)) {
            prefs.edit().putBoolean(KEY_WIFI_ONLY_PLAYBACK, true).apply()
        }
        if (!prefs.contains(KEY_WIFI_ONLY_DOWNLOAD)) {
            prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOAD, true).apply()
        }
        themeModeState = prefs.getInt(KEY_THEME_MODE, 0)
        keepScreenOnState = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)
        danmakuEnabledState = prefs.getBoolean(KEY_DANMAKU_ENABLED, true)
        danmakuOpacityState = prefs.getFloat(KEY_DANMAKU_OPACITY, 1f)
        danmakuTextScaleState = prefs.getFloat(KEY_DANMAKU_TEXT_SCALE, 1f)
        danmakuAreaRatioState = prefs.getFloat(KEY_DANMAKU_AREA_RATIO, 0.5f)
        danmakuHintShownState = prefs.getBoolean(KEY_DANMAKU_HINT_SHOWN, false)
    }

    /** 播放时是否显示弹幕。 */
    override var danmakuEnabled: Boolean
        get() = danmakuEnabledState
        set(value) {
            danmakuEnabledState = value
            prefs.edit().putBoolean(KEY_DANMAKU_ENABLED, value).apply()
        }

    /** 弹幕不透明度，1f 为完全不透明。 */
    override var danmakuOpacity: Float
        get() = danmakuOpacityState
        set(value) {
            danmakuOpacityState = value.coerceIn(0.1f, 1f)
            prefs.edit().putFloat(KEY_DANMAKU_OPACITY, danmakuOpacityState).apply()
        }

    /** 弹幕字号缩放，1f 为标准字号。 */
    override var danmakuTextScale: Float
        get() = danmakuTextScaleState
        set(value) {
            danmakuTextScaleState = value.coerceIn(SettingsPort.MIN_DANMAKU_TEXT_SCALE, SettingsPort.MAX_DANMAKU_TEXT_SCALE)
            prefs.edit().putFloat(KEY_DANMAKU_TEXT_SCALE, danmakuTextScaleState).apply()
        }

    /** 弹幕显示区域占播放器高度的比例。 */
    override var danmakuAreaRatio: Float
        get() = danmakuAreaRatioState
        set(value) {
            danmakuAreaRatioState = value.coerceIn(0.25f, 1f)
            prefs.edit().putFloat(KEY_DANMAKU_AREA_RATIO, danmakuAreaRatioState).apply()
        }

    /** 是否已经展示过「长按可调整显示」的首次提示。 */
    override var danmakuHintShown: Boolean
        get() = danmakuHintShownState
        set(value) {
            danmakuHintShownState = value
            prefs.edit().putBoolean(KEY_DANMAKU_HINT_SHOWN, value).apply()
        }

    /** 播放视频时是否保持屏幕常亮，默认关闭。 */
    override var keepScreenOnWhilePlaying: Boolean
        get() = keepScreenOnState
        set(value) {
            keepScreenOnState = value
            prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()
        }

    override var themeMode: Int
        get() = themeModeState
        set(value) {
            themeModeState = value
            prefs.edit().putInt(KEY_THEME_MODE, value).apply()
        }

    override var wifiOnlyPlayback: Boolean
        get() = prefs.getBoolean(KEY_WIFI_ONLY_PLAYBACK, true)
        set(value) = prefs.edit().putBoolean(KEY_WIFI_ONLY_PLAYBACK, value).apply()

    override var wifiOnlyDownload: Boolean
        get() = prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOAD, true)
        set(value) = prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOAD, value).apply()

    /** Release tag of the update prompt the user last dismissed with "稍后". */
    override var updatePromptedTag: String
        get() = prefs.getString(KEY_UPDATE_PROMPTED_TAG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_UPDATE_PROMPTED_TAG, value).apply()
}
