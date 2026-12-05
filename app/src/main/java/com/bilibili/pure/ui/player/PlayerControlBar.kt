package com.bilibili.pure.ui.player

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ContextThemeWrapper
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import com.bilibili.pure.R
import com.bilibili.pure.data.model.QualityOption
import com.bilibili.pure.data.model.SubtitleTrack
import androidx.media3.ui.PlayerView

class PlayerControlBar(
    private val onQualitySelected: (QualityOption) -> Unit,
    private val onSubtitleSelected: (SubtitleTrack?) -> Unit,
    private val onDanmakuToggle: () -> Unit = {},
    private val onDanmakuSettingsChanged: (opacity: Float, textScale: Float, areaRatio: Float) -> Unit =
        { _, _, _ -> }
) {
    private var speedCtl: SpeedController? = null

    private var speedButton: TextView? = null
    private var qualityButton: TextView? = null
    private var subtitleButton: TextView? = null
    private var danmakuButton: TextView? = null

    private var currentSpeed = 1.0f
    private var currentQuality: QualityOption? = null
    private var availableQualities: List<QualityOption> = emptyList()
    private var availableSubtitles: List<SubtitleTrack> = emptyList()
    private var currentSubtitle: SubtitleTrack? = null
    private var subtitleEnabled: Boolean = false

    private var danmakuEnabled = true
    private var danmakuOpacity = 1f
    private var danmakuTextScale = 1f
    private var danmakuAreaRatio = 0.5f

    fun attach(ctx: Context, playerView: PlayerView, speedCtl: SpeedController) {
        this.speedCtl = speedCtl

        val settingsId = ctx.resources.getIdentifier("exo_settings", "id", ctx.packageName)
        if (settingsId == 0) return

        val settingsView = playerView.findViewById<View>(settingsId)
        val row = settingsView?.parent as? ViewGroup ?: return

        // 每次 addView(0) 插到最左侧，因此按“从右到左”的顺序添加。
        if (qualityButton == null) {
            qualityButton = createQualityButton(ctx).also { row.addView(it, 0) }
        }
        if (speedButton == null) {
            speedButton = createSpeedButton(ctx).also { row.addView(it, 0) }
        }
        if (subtitleButton == null) {
            subtitleButton = createSubtitleButton(ctx).also { row.addView(it, 0) }
        }
        if (danmakuButton == null) {
            danmakuButton = createDanmakuButton(ctx).also { row.addView(it, 0) }
        }
    }

    fun update(
        newSpeed: Float,
        newQuality: QualityOption?,
        newQualities: List<QualityOption>,
        newSubtitles: List<SubtitleTrack>,
        newCurrentSubtitle: SubtitleTrack?,
        newSubtitleEnabled: Boolean,
        newDanmakuEnabled: Boolean,
        newDanmakuOpacity: Float,
        newDanmakuTextScale: Float,
        newDanmakuAreaRatio: Float
    ) {
        currentSpeed = newSpeed
        currentQuality = newQuality
        availableQualities = newQualities
        availableSubtitles = newSubtitles
        currentSubtitle = newCurrentSubtitle
        subtitleEnabled = newSubtitleEnabled
        danmakuEnabled = newDanmakuEnabled
        danmakuOpacity = newDanmakuOpacity
        danmakuTextScale = newDanmakuTextScale
        danmakuAreaRatio = newDanmakuAreaRatio

        speedButton?.text = "%.1fx".format(currentSpeed)
        applyDanmakuButtonState()

        val qb = qualityButton ?: return
        qb.visibility = if (newQualities.size > 1) View.VISIBLE else View.GONE
        qb.text = currentQuality?.description ?: "画质"

        val sb = subtitleButton ?: return
        if (newSubtitles.isEmpty()) {
            sb.visibility = View.GONE
        } else {
            sb.visibility = View.VISIBLE
            sb.text = when {
                !newSubtitleEnabled -> "CC"
                newCurrentSubtitle?.isAiSubtitle == true -> "AI"
                newCurrentSubtitle != null -> newCurrentSubtitle.lanDoc.take(2)
                else -> "CC"
            }
        }
    }

    private fun createDanmakuButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnSize = (40 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = "弹"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = 9 * density
                setColor(DANMAKU_ACTIVE_COLOR)
            }
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setOnClickListener {
                danmakuEnabled = !danmakuEnabled
                applyDanmakuButtonState()
                onDanmakuToggle()
            }
            setOnLongClickListener { anchor ->
                showDanmakuMenu(ctx, anchor)
                true
            }
        }
    }

    private fun applyDanmakuButtonState() {
        val button = danmakuButton ?: return
        button.alpha = if (danmakuEnabled) 1f else 0.45f
        (button.background as? GradientDrawable)?.setColor(
            if (danmakuEnabled) DANMAKU_ACTIVE_COLOR else DANMAKU_INACTIVE_COLOR
        )
    }

    private fun showDanmakuMenu(ctx: Context, anchor: View) {
        val darkCtx = ContextThemeWrapper(ctx, R.style.ThemeOverlay_Bilibili_DarkPopup)
        val popup = PopupMenu(darkCtx, anchor, Gravity.TOP)
        popup.menu.add(0, HEADER_ID, 0, "弹幕设置").isEnabled = false

        val areaOptions = listOf(0.25f to "1/4", 0.5f to "1/2", 0.75f to "3/4", 1f to "全屏")
        val areaMenu = popup.menu.addSubMenu(0, 0, 1, "显示区域")
        areaOptions.forEachIndexed { index, (value, label) ->
            areaMenu.add(AREA_GROUP, AREA_BASE + index, index, label).apply {
                isCheckable = true
                isChecked = kotlin.math.abs(danmakuAreaRatio - value) < 0.01f
            }
        }
        areaMenu.setGroupCheckable(AREA_GROUP, true, false)

        val opacityOptions = listOf(1f to "100%", 0.75f to "75%", 0.5f to "50%", 0.25f to "25%")
        val opacityMenu = popup.menu.addSubMenu(0, 0, 2, "透明度")
        opacityOptions.forEachIndexed { index, (value, label) ->
            opacityMenu.add(OPACITY_GROUP, OPACITY_BASE + index, index, label).apply {
                isCheckable = true
                isChecked = kotlin.math.abs(danmakuOpacity - value) < 0.01f
            }
        }
        opacityMenu.setGroupCheckable(OPACITY_GROUP, true, false)

        val scaleOptions = listOf(0.8f to "小", 1f to "标准", 1.2f to "大")
        val scaleMenu = popup.menu.addSubMenu(0, 0, 3, "字号")
        scaleOptions.forEachIndexed { index, (value, label) ->
            scaleMenu.add(SCALE_GROUP, SCALE_BASE + index, index, label).apply {
                isCheckable = true
                isChecked = kotlin.math.abs(danmakuTextScale - value) < 0.01f
            }
        }
        scaleMenu.setGroupCheckable(SCALE_GROUP, true, false)

        popup.setOnMenuItemClickListener { item ->
            when (item.groupId) {
                AREA_GROUP -> {
                    danmakuAreaRatio = areaOptions[item.itemId - AREA_BASE].first
                    notifyDanmakuSettingsChanged()
                }
                OPACITY_GROUP -> {
                    danmakuOpacity = opacityOptions[item.itemId - OPACITY_BASE].first
                    notifyDanmakuSettingsChanged()
                }
                SCALE_GROUP -> {
                    danmakuTextScale = scaleOptions[item.itemId - SCALE_BASE].first
                    notifyDanmakuSettingsChanged()
                }
                else -> return@setOnMenuItemClickListener false
            }
            true
        }
        popup.show()
    }

    private fun notifyDanmakuSettingsChanged() {
        onDanmakuSettingsChanged(danmakuOpacity, danmakuTextScale, danmakuAreaRatio)
    }

    private fun createSubtitleButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnSize = (48 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = "CC"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setOnClickListener { anchor ->
                val subtitles = availableSubtitles
                if (subtitles.isEmpty()) return@setOnClickListener
                val darkCtx = ContextThemeWrapper(ctx, R.style.ThemeOverlay_Bilibili_DarkPopup)
                val popup = PopupMenu(darkCtx, anchor, Gravity.TOP)

                popup.menu.add(0, -1, 0, "关闭字幕").apply {
                    isChecked = !subtitleEnabled
                }
                subtitles.forEachIndexed { i, track ->
                    popup.menu.add(0, i, 0, track.displayName).apply {
                        isChecked = track.id == currentSubtitle?.id && subtitleEnabled
                    }
                }

                popup.menu.setGroupCheckable(0, true, false)

                popup.setOnMenuItemClickListener { item ->
                    if (item.itemId == -1) {
                        onSubtitleSelected(null)
                    } else {
                        val track = subtitles.getOrNull(item.itemId)
                        if (track != null) {
                            onSubtitleSelected(track)
                        }
                    }
                    true
                }
                popup.show()
            }
        }
    }

    private fun createSpeedButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnSize = (48 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = "1.0x"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setOnClickListener { anchor ->
                val ctl = speedCtl ?: return@setOnClickListener
                val darkCtx = ContextThemeWrapper(ctx, R.style.ThemeOverlay_Bilibili_DarkPopup)
                val popup = PopupMenu(darkCtx, anchor, Gravity.TOP)
                val speeds = listOf(0.5f, 1.0f, 2.0f, 3.0f)

                popup.menu.setGroupCheckable(0, true, false)
                speeds.forEachIndexed { i, speed ->
                    popup.menu.add(0, i, 0, "%.1fx".format(speed)).apply {
                        isChecked = speed == ctl.baseSpeed
                    }
                }

                popup.setOnMenuItemClickListener { item ->
                    val speed = speeds.getOrNull(item.itemId) ?: return@setOnMenuItemClickListener false
                    ctl.setBase(speed)
                    true
                }
                popup.show()
            }
        }
    }

    private fun createQualityButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnSize = (48 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = currentQuality?.description ?: "画质"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                btnSize
            ).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setMinWidth(btnSize)
            setPadding((4 * density).toInt(), 0, (4 * density).toInt(), 0)
            setOnClickListener { anchor ->
                val qualities = availableQualities
                if (qualities.size <= 1) return@setOnClickListener
                val darkCtx = ContextThemeWrapper(ctx, R.style.ThemeOverlay_Bilibili_DarkPopup)
                val popup = PopupMenu(darkCtx, anchor, Gravity.TOP)

                popup.menu.setGroupCheckable(0, true, false)
                qualities.forEachIndexed { i, q ->
                    popup.menu.add(0, i, 0, q.description).apply {
                        isChecked = q.quality == currentQuality?.quality
                    }
                }

                popup.setOnMenuItemClickListener { item ->
                    val quality = qualities.getOrNull(item.itemId)
                    if (quality != null) {
                        onQualitySelected(quality)
                    }
                    true
                }
                popup.show()
            }
        }
    }

    private companion object {
        const val DANMAKU_ACTIVE_COLOR = 0xFFFB7299.toInt()
        const val DANMAKU_INACTIVE_COLOR = 0x33FFFFFF

        const val HEADER_ID = -100
        const val AREA_GROUP = 1
        const val OPACITY_GROUP = 2
        const val SCALE_GROUP = 3
        const val AREA_BASE = 100
        const val OPACITY_BASE = 200
        const val SCALE_BASE = 300
    }
}
