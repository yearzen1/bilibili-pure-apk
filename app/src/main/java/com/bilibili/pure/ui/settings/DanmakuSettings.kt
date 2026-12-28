package com.bilibili.pure.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bilibili.pure.domain.port.SettingsPort
import com.bilibili.pure.ui.common.LocalSettings
import com.bilibili.pure.ui.player.PlayerPanelConfig
import com.bilibili.pure.util.fixPic
import kotlin.math.roundToInt

@Composable
internal fun DanmakuSettings(cover: String?) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 760.dp
        val scroll = rememberScrollState()
        if (wide) {
            Row(Modifier.widthIn(max = 1080.dp).fillMaxWidth().verticalScroll(scroll)
                .padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Box(Modifier.weight(1.1f)) { DanmakuPreview(cover) }
                Box(Modifier.weight(1f)) { Controls() }
            }
        } else {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(scroll)
                .padding(horizontal = 16.dp, vertical = 8.dp)) {
                DanmakuPreview(cover)
                Spacer(Modifier.height(12.dp))
                Controls()
            }
        }
    }
}

@Composable
private fun DanmakuPreview(cover: String?) {
    val settings = LocalSettings.current
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(12.dp))) {
        // 无历史封面时用本地绘制的色块山景，不请求额外图片。
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawRect(Brush.verticalGradient(listOf(Color(0xFF596997), Color(0xFFEFAB9D), Color(0xFFFFE0AF))))
            drawCircle(Color(0xFFFFE7C1), h * .12f, Offset(w * .72f, h * .48f))
            drawPath(Path().apply {
                moveTo(0f, h * .72f)
                lineTo(w * .34f, h * .3f)
                lineTo(w * .67f, h * .75f)
                lineTo(w, h * .43f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }, Color(0xFF525578))
            drawPath(Path().apply {
                moveTo(0f, h * .61f)
                lineTo(w * .47f, h * .88f)
                lineTo(w, h * .56f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }, Color(0xFF242F4C))
        }
        if (!cover.isNullOrBlank()) {
            AsyncImage(fixPic(cover), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
        if (settings.danmakuEnabled) {
            val white = Color.White.copy(alpha = settings.danmakuOpacity)
            val preview = MaterialTheme.typography.titleMedium.copy(
                color = white, fontWeight = FontWeight.Bold, fontSize = (16 * settings.danmakuTextScale).sp,
                shadow = Shadow(Color.Black.copy(alpha = settings.danmakuOpacity), Offset(1f, 2f), 6f))
            Box(Modifier.fillMaxWidth().fillMaxHeight(settings.danmakuAreaRatio)
                .background(Color.Black.copy(alpha = .16f)).padding(horizontal = 14.dp, vertical = 4.dp)) {
                Text("弹幕预览", Modifier.align(Alignment.TopStart), style = preview)
                Text("${(settings.danmakuAreaRatio * 100).roundToInt()}%", Modifier.align(Alignment.BottomEnd), style = preview)
            }
        }
    }
}

@Composable
private fun Controls() {
    val settings = LocalSettings.current
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        ToggleRow("显示弹幕", settings.danmakuEnabled) { settings.danmakuEnabled = it }
        Scale("不透明度", settings.danmakuOpacity, 0.1f..1f) { settings.danmakuOpacity = it }
        Scale("字号", settings.danmakuTextScale, SettingsPort.MIN_DANMAKU_TEXT_SCALE..SettingsPort.MAX_DANMAKU_TEXT_SCALE,
            steps = PlayerPanelConfig.DANMAKU_TEXT_STEPS) { settings.danmakuTextScale = it }
        Text("显示区域", Modifier.padding(top = 14.dp, bottom = 10.dp), style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.fillMaxWidth().selectableGroup().clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant)) {
            for ((ratio, label) in PlayerPanelConfig.DANMAKU_AREAS) {
                val active = settings.danmakuAreaRatio == ratio
                Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (active) colors.primary else Color.Transparent)
                    .selectable(active, role = Role.RadioButton) { settings.danmakuAreaRatio = ratio },
                    contentAlignment = Alignment.Center) {
                    Text(label, color = if (active) colors.onPrimary else colors.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(26.dp))
        OutlinedButton(onClick = {
            settings.danmakuEnabled = true
            settings.danmakuOpacity = PlayerPanelConfig.DEFAULT_DANMAKU_OPACITY
            settings.danmakuTextScale = PlayerPanelConfig.DEFAULT_DANMAKU_TEXT_SCALE
            settings.danmakuAreaRatio = PlayerPanelConfig.DEFAULT_DANMAKU_AREA
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
            Text("恢复默认设置", color = colors.onSurface)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Scale(title: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, update: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.bodyMedium)
    }
    Slider(value, onValueChange = update, valueRange = range, steps = steps)
    HorizontalDivider()
}
