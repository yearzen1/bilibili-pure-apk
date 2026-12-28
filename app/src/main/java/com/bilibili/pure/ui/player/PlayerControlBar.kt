package com.bilibili.pure.ui.player

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.ui.PlayerView
import com.bilibili.pure.domain.model.QualityOption
import com.bilibili.pure.domain.model.SubtitleTrack

class PlayerControlBar(
    private val onShowPanel: (PlayerPanelType) -> Unit,
    private val onDanmakuToggle: () -> Unit = {}
) {
    private var speedButton: TextView? = null
    private var qualityButton: TextView? = null
    private var subtitleButton: TextView? = null
    private var danmakuButton: TextView? = null
    private var audioButton: TextView? = null

    private var availableQualities: List<QualityOption> = emptyList()
    private var availableSubtitles: List<SubtitleTrack> = emptyList()
    private var currentQuality: QualityOption? = null
    private var currentSubtitle: SubtitleTrack? = null
    private var subtitleEnabled = false
    private var danmakuEnabled = true
    private var danmakuButtonEnabledApplied: Boolean? = null

    // 切换分 P 或重试时会重建 PlayerView，旧按钮不能沿用。
    fun detach() {
        speedButton = null
        qualityButton = null
        subtitleButton = null
        danmakuButton = null
        audioButton = null
        danmakuButtonEnabledApplied = null
    }

    fun attach(ctx: Context, playerView: PlayerView) {
        val settingsId = ctx.resources.getIdentifier("exo_settings", "id", ctx.packageName)
        if (settingsId == 0) return

        val settingsView = playerView.findViewById<View>(settingsId)
        val row = settingsView?.parent as? ViewGroup ?: return

        // 设计稿中不再保留 Media3 设置齿轮，音频入口由「音频」按钮承担。
        settingsView.visibility = View.GONE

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
        if (audioButton == null) {
            audioButton = createAudioButton(ctx).also {
                row.addView(it, minOf(4, row.childCount))
            }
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
        newDanmakuAvailable: Boolean,
        newAudioAvailable: Boolean,
        compact: Boolean
    ) {
        availableQualities = newQualities
        availableSubtitles = newSubtitles
        currentQuality = newQuality
        currentSubtitle = newCurrentSubtitle
        subtitleEnabled = newSubtitleEnabled
        danmakuEnabled = newDanmakuEnabled

        speedButton?.setTextIfChanged(PlayerPanelConfig.formatSpeed(newSpeed))
        applyDanmakuButtonState()

        // 窄窗保留内置播放与全屏键，其他选项从右上角播放设置进入。
        speedButton?.setVisibilityIfChanged(if (compact) View.GONE else View.VISIBLE)
        val qb = qualityButton ?: return
        qb.setVisibilityIfChanged(if (!compact && newQuality != null) View.VISIBLE else View.GONE)
        qb.setTextIfChanged(newQuality?.description ?: "画质")
        qb.contentDescription = newQuality?.let { "画质，${it.description}" } ?: "画质"
        qb.isClickable = newQualities.size > 1

        val sb = subtitleButton ?: return
        if (compact || newSubtitles.isEmpty()) {
            sb.setVisibilityIfChanged(View.GONE)
        } else {
            sb.setVisibilityIfChanged(View.VISIBLE)
            sb.setTextIfChanged(
                when {
                    !newSubtitleEnabled -> "CC"
                    newCurrentSubtitle?.isAiSubtitle == true -> "AI"
                    newCurrentSubtitle != null -> newCurrentSubtitle.lanDoc.take(2)
                    else -> "CC"
                }
            )
        }

        danmakuButton?.setVisibilityIfChanged(if (!compact && newDanmakuAvailable) View.VISIBLE else View.GONE)
        audioButton?.setVisibilityIfChanged(if (!compact && newAudioAvailable) View.VISIBLE else View.GONE)
    }

    fun setSpeedLabel(speed: Float) {
        speedButton?.setTextIfChanged(PlayerPanelConfig.formatSpeed(speed))
    }

    /** 值没变就不写，避免无谓的 requestLayout / invalidate。 */
    private fun TextView.setTextIfChanged(value: CharSequence) {
        if (text?.toString() == value.toString()) return
        text = value
    }

    private fun View.setVisibilityIfChanged(value: Int) {
        if (visibility != value) visibility = value
    }

    private fun createDanmakuButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnWidth = (44 * density).toInt()
        val btnHeight = (48 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = "弹幕"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(DANMAKU_ACTIVE_COLOR)
            contentDescription = "弹幕，已开启"
            layoutParams = LinearLayout.LayoutParams(btnWidth, btnHeight).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setOnClickListener { onDanmakuToggle() }
            setOnLongClickListener {
                onShowPanel(PlayerPanelType.DANMAKU)
                true
            }
        }
    }

    private fun applyDanmakuButtonState() {
        val button = danmakuButton ?: return
        if (danmakuButtonEnabledApplied == danmakuEnabled) return
        danmakuButtonEnabledApplied = danmakuEnabled
        button.setTextColor(if (danmakuEnabled) DANMAKU_ACTIVE_COLOR else DANMAKU_INACTIVE_COLOR)
        button.contentDescription = if (danmakuEnabled) "弹幕，已开启" else "弹幕，已关闭"
    }

    private fun createAudioButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnSize = (48 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = "音频"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            contentDescription = "音频轨道"
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setOnClickListener { onShowPanel(PlayerPanelType.AUDIO) }
        }
    }

    private fun createSubtitleButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnSize = (48 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = "CC"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            visibility = View.GONE
            contentDescription = "字幕"
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setOnClickListener {
                if (availableSubtitles.isNotEmpty()) {
                    onShowPanel(PlayerPanelType.SUBTITLE)
                }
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
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            contentDescription = "倍速"
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setOnClickListener { onShowPanel(PlayerPanelType.SPEED) }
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
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            contentDescription = "画质"
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                btnSize
            ).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setMinWidth(btnSize)
            setPadding((4 * density).toInt(), 0, (4 * density).toInt(), 0)
            setOnClickListener {
                if (availableQualities.size > 1) {
                    onShowPanel(PlayerPanelType.QUALITY)
                }
            }
        }
    }

    private companion object {
        const val DANMAKU_ACTIVE_COLOR = 0xFFFA407A.toInt()
        const val DANMAKU_INACTIVE_COLOR = 0x61FFFFFF
    }
}
