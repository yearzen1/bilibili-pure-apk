package com.bilibili.pure.data.local

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object AppSettings {
    const val MIN_DANMAKU_TEXT_SCALE = 0.6f
    const val MAX_DANMAKU_TEXT_SCALE = 1.8f

    private const val PREFS_NAME = "bili_settings"
    private const val KEY_WIFI_ONLY_PLAYBACK = "wifi_only_playback"
    private const val KEY_WIFI_ONLY_DOWNLOAD = "wifi_only_download"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_UPDATE_PROMPTED_TAG = "update_prompted_tag"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on_while_playing"
    private const val KEY_DANMAKU_ENABLED = "danmaku_enabled"
    private const val KEY_DANMAKU_OPACITY = "danmaku_opacity"
    private const val KEY_DANMAKU_TEXT_SCALE = "danmaku_text_scale"
    private const val KEY_DANMAKU_AREA_RATIO = "danmaku_area_ratio"
    private const val KEY_DANMAKU_HINT_SHOWN = "danmaku_hint_shown"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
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

    private var themeModeState by mutableIntStateOf(0)

    private var keepScreenOnState by mutableStateOf(false)

    private var danmakuEnabledState by mutableStateOf(true)
    private var danmakuOpacityState by mutableFloatStateOf(1f)
    private var danmakuTextScaleState by mutableFloatStateOf(1f)
    private var danmakuAreaRatioState by mutableFloatStateOf(0.5f)
    private var danmakuHintShownState by mutableStateOf(false)

    /** 播放时是否显示弹幕。 */
    var danmakuEnabled: Boolean
        get() = danmakuEnabledState
        set(value) {
            danmakuEnabledState = value
            prefs.edit().putBoolean(KEY_DANMAKU_ENABLED, value).apply()
        }

    /** 弹幕不透明度，1f 为完全不透明。 */
    var danmakuOpacity: Float
        get() = danmakuOpacityState
        set(value) {
            danmakuOpacityState = value.coerceIn(0.1f, 1f)
            prefs.edit().putFloat(KEY_DANMAKU_OPACITY, danmakuOpacityState).apply()
        }

    /** 弹幕字号缩放，1f 为标准字号，支持 0.6–1.8 自定义。 */
    var danmakuTextScale: Float
        get() = danmakuTextScaleState
        set(value) {
            danmakuTextScaleState = value.coerceIn(MIN_DANMAKU_TEXT_SCALE, MAX_DANMAKU_TEXT_SCALE)
            prefs.edit().putFloat(KEY_DANMAKU_TEXT_SCALE, danmakuTextScaleState).apply()
        }

    /** 弹幕显示区域占播放器高度的比例。 */
    var danmakuAreaRatio: Float
        get() = danmakuAreaRatioState
        set(value) {
            danmakuAreaRatioState = value.coerceIn(0.25f, 1f)
            prefs.edit().putFloat(KEY_DANMAKU_AREA_RATIO, danmakuAreaRatioState).apply()
        }

    /** 是否已经展示过「长按可调整显示」的首次提示。 */
    var danmakuHintShown: Boolean
        get() = danmakuHintShownState
        set(value) {
            danmakuHintShownState = value
            prefs.edit().putBoolean(KEY_DANMAKU_HINT_SHOWN, value).apply()
        }

    /** 播放视频时是否保持屏幕常亮，默认关闭。 */
    var keepScreenOnWhilePlaying: Boolean
        get() = keepScreenOnState
        set(value) {
            keepScreenOnState = value
            prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()
        }

    var themeMode: Int
        get() = themeModeState
        set(value) {
            themeModeState = value
            prefs.edit().putInt(KEY_THEME_MODE, value).apply()
        }

    var wifiOnlyPlayback: Boolean
        get() = prefs.getBoolean(KEY_WIFI_ONLY_PLAYBACK, true)
        set(value) = prefs.edit().putBoolean(KEY_WIFI_ONLY_PLAYBACK, value).apply()

    var wifiOnlyDownload: Boolean
        get() = prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOAD, true)
        set(value) = prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOAD, value).apply()

    /** Release tag of the update prompt the user last dismissed with "稍后". */
    var updatePromptedTag: String
        get() = prefs.getString(KEY_UPDATE_PROMPTED_TAG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_UPDATE_PROMPTED_TAG, value).apply()

    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }
}
