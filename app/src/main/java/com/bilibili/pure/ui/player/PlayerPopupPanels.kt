package com.bilibili.pure.ui.player

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Player
import com.bilibili.pure.domain.port.SettingsPort
import com.bilibili.pure.ui.common.LocalSettings
import com.bilibili.pure.domain.model.QualityOption
import com.bilibili.pure.domain.model.SubtitleTrack
import kotlin.math.roundToInt

private val PanelSurfaceColor = Color(0xFF1C1C22)
private val PanelAccent = Color(0xFFD0BCFF)
private val PanelAccentDark = Color(0xFF21005D)
private val PanelText = Color.White
private val PanelMuted = Color(0x99FFFFFF)
private val PanelSelectedBg = Color(0x1FD0BCFF)
private val PanelDivider = Color(0x14FFFFFF)
private val PanelPreview = Color(0xFF0A0A0C)

@Composable
fun PlayerPopupHost(
    type: PlayerPanelType,
    uiState: PlayerUiState,
    player: Player,
    speedCtl: SpeedController,
    onDismiss: () -> Unit,
    onQualitySelected: (QualityOption) -> Unit,
    onSubtitleSelected: (SubtitleTrack?) -> Unit,
    onSpeedSelected: (Float) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.18f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
        ) {
            val panelInteraction = remember { MutableInteractionSource() }
            val maxPanelHeight = (maxHeight - 80.dp).coerceAtLeast(180.dp)
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 64.dp, top = 16.dp)
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxPanelHeight)
                    .clickable(
                        interactionSource = panelInteraction,
                        indication = null
                    ) {},
                color = PanelSurfaceColor,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                shadowElevation = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (type) {
                        PlayerPanelType.QUALITY -> QualityPanelContent(
                            uiState = uiState,
                            onSelect = onQualitySelected,
                            onClose = onDismiss
                        )
                        PlayerPanelType.SPEED -> SpeedPanelContent(
                            speedCtl = speedCtl,
                            onSpeedSelected = onSpeedSelected,
                            onClose = onDismiss
                        )
                        PlayerPanelType.SUBTITLE -> SubtitlePanelContent(
                            uiState = uiState,
                            onSelect = onSubtitleSelected,
                            onClose = onDismiss
                        )
                        PlayerPanelType.AUDIO -> AudioPanelContent(
                            player = player,
                            onClose = onDismiss
                        )
                        PlayerPanelType.DANMAKU -> DanmakuPanelContent(onClose = onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelHeader(title: String, subtitle: String, onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = PanelText,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = PanelMuted,
                fontSize = 10.sp
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(30.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "关闭",
                tint = PanelMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun PanelMenuRow(
    label: String,
    selected: Boolean,
    badge: String? = null,
    detail: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) PanelSelectedBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = if (selected) PanelAccent else PanelText.copy(alpha = 0.82f),
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (detail != null) {
                Text(
                    text = detail,
                    color = PanelMuted,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (badge != null) {
            PanelBadge(badge)
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "已选中",
                tint = PanelAccent,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun PanelBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x26D0BCFF))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = PanelAccent,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun PanelChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) PanelAccent else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) PanelAccentDark else PanelText.copy(alpha = 0.82f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = PanelMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium
    )
}

@Composable
private fun QualityPanelContent(
    uiState: PlayerUiState,
    onSelect: (QualityOption) -> Unit,
    onClose: () -> Unit
) {
    PanelHeader(
        title = "画质",
        subtitle = "当前 ${uiState.currentQuality?.description ?: "—"} · 选择后立即切换",
        onClose = onClose
    )
    if (uiState.availableQualities.isEmpty()) {
        Text("暂无可选画质", color = PanelMuted, fontSize = 12.sp)
    } else {
        uiState.availableQualities.forEachIndexed { index, quality ->
            PanelMenuRow(
                label = quality.description,
                selected = quality.quality == uiState.currentQuality?.quality,
                badge = if (index == 0) "推荐" else null,
                onClick = {
                    onSelect(quality)
                    onClose()
                }
            )
        }
    }
    Text("切换画质会保留当前播放进度", color = PanelMuted, fontSize = 9.sp)
}

@Composable
private fun SpeedPanelContent(
    speedCtl: SpeedController,
    onSpeedSelected: (Float) -> Unit,
    onClose: () -> Unit
) {
    PanelHeader(
        title = "倍速",
        subtitle = "当前 ${PlayerPanelConfig.formatSpeed(speedCtl.baseSpeed)} · 选择后立即生效",
        onClose = onClose
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PlayerPanelConfig.SPEEDS.chunked(4).forEach { rowSpeeds ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowSpeeds.forEach { speed ->
                    PanelChip(
                        label = PlayerPanelConfig.formatSpeed(speed),
                        selected = speed == speedCtl.baseSpeed,
                        modifier = Modifier.weight(1f),
                        height = 44.dp,
                        onClick = {
                            onSpeedSelected(speed)
                            onClose()
                        }
                    )
                }
            }
        }
    }
    Surface(
        color = PanelPreview,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, PanelDivider)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "长按画面可临时倍速，松手恢复",
                color = PanelText.copy(alpha = 0.82f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "按钮倍速与长按倍速互不影响",
                color = PanelMuted,
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun SubtitlePanelContent(
    uiState: PlayerUiState,
    onSelect: (SubtitleTrack?) -> Unit,
    onClose: () -> Unit
) {
    val currentLabel = if (uiState.subtitleEnabled) {
        uiState.currentSubtitle?.lanDoc ?: "已关闭"
    } else {
        "已关闭"
    }
    PanelHeader(
        title = "字幕",
        subtitle = "当前 $currentLabel · 选择后立即生效",
        onClose = onClose
    )
    PanelMenuRow(
        label = "关闭字幕",
        selected = !uiState.subtitleEnabled,
        onClick = {
            onSelect(null)
            onClose()
        }
    )
    uiState.availableSubtitles.forEach { track ->
        PanelMenuRow(
            label = track.lanDoc,
            selected = uiState.subtitleEnabled && track.id == uiState.currentSubtitle?.id,
            badge = if (track.isAiSubtitle) "AI" else null,
            onClick = {
                onSelect(track)
                onClose()
            }
        )
    }
    Text("拖动字幕可调整位置；列表支持滚动", color = PanelMuted, fontSize = 9.sp)
}

@Composable
private fun AudioPanelContent(
    player: Player,
    onClose: () -> Unit
) {
    val choices = remember(player.currentTracks) { AudioTrackSelector.choices(player) }
    val current = choices.firstOrNull { it.selected }?.label ?: "默认音轨"
    PanelHeader(
        title = "音频",
        subtitle = "当前 $current · 不再包含倍速",
        onClose = onClose
    )
    if (choices.isEmpty()) {
        Text("当前视频无可用音轨", color = PanelMuted, fontSize = 12.sp)
    } else {
        choices.forEach { choice ->
            PanelMenuRow(
                label = choice.label,
                detail = choice.detail,
                selected = choice.selected,
                onClick = {
                    AudioTrackSelector.select(player, choice)
                    onClose()
                }
            )
        }
    }
    Text(
        text = "倍速已移至控制栏独立按钮",
        color = PanelAccent,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium
    )
}

@Composable
private fun DanmakuPanelContent(onClose: () -> Unit) {
    val context = LocalContext.current
    val settings = LocalSettings.current
    val enabled = settings.danmakuEnabled
    val opacity = settings.danmakuOpacity
    val textScale = settings.danmakuTextScale
    val area = settings.danmakuAreaRatio

    PanelHeader(
        title = "弹幕设置",
        subtitle = "调整后立即生效",
        onClose = onClose
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("显示弹幕", color = PanelText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("关闭后隐藏并停止加载", color = PanelMuted, fontSize = 10.sp)
        }
        Switch(
            checked = enabled,
            onCheckedChange = { settings.danmakuEnabled = it },
            colors = SwitchDefaults.colors(
                checkedThumbColor = PanelAccentDark,
                checkedTrackColor = PanelAccent,
                uncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.12f),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(PanelDivider)
    )

    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionLabel("显示区域")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PlayerPanelConfig.DANMAKU_AREAS.chunked(2).forEach { rowAreas ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowAreas.forEach { (value, label) ->
                            PanelChip(
                                label = label,
                                selected = kotlin.math.abs(area - value) < 0.01f,
                                modifier = Modifier.weight(1f),
                                height = 36.dp,
                                onClick = { settings.danmakuAreaRatio = value }
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel("字号")
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = PlayerPanelConfig.formatDanmakuTextScale(textScale),
                    color = PanelAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Slider(
                value = textScale,
                onValueChange = { settings.danmakuTextScale = it },
                valueRange = SettingsPort.MIN_DANMAKU_TEXT_SCALE..SettingsPort.MAX_DANMAKU_TEXT_SCALE,
                steps = 23,
                colors = SliderDefaults.colors(
                    thumbColor = PanelAccent,
                    activeTrackColor = PanelAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                )
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("小", color = PanelMuted, fontSize = 9.sp)
                Spacer(modifier = Modifier.weight(1f))
                Text("大", color = PanelMuted, fontSize = 9.sp)
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel("透明度")
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${(opacity * 100f).roundToInt()}%",
                    color = PanelAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Slider(
                value = opacity,
                onValueChange = { settings.danmakuOpacity = it },
                valueRange = 0.1f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = PanelAccent,
                    activeTrackColor = PanelAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                )
            )
            SectionLabel("预览")
            val previewAlpha = if (enabled) opacity else (opacity * 0.35f).coerceAtLeast(0.15f)
            Surface(
                color = PanelPreview,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, PanelDivider)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "这是一条弹幕预览",
                        color = Color.White.copy(alpha = previewAlpha),
                        fontSize = (14f * textScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = "彩色弹幕同样生效",
                        color = Color(0xFFFFE066).copy(alpha = previewAlpha),
                        fontSize = (14f * textScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = if (enabled) "透明度 / 字号即时同步" else "开启后可预览",
                        color = PanelMuted,
                        fontSize = 9.sp
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            onClick = {
                settings.danmakuEnabled = true
                settings.danmakuAreaRatio = PlayerPanelConfig.DEFAULT_DANMAKU_AREA
                settings.danmakuOpacity = PlayerPanelConfig.DEFAULT_DANMAKU_OPACITY
                settings.danmakuTextScale = PlayerPanelConfig.DEFAULT_DANMAKU_TEXT_SCALE
                Toast.makeText(context, "已恢复默认弹幕设置", Toast.LENGTH_SHORT).show()
            },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                tint = PanelMuted,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.size(4.dp))
            Text("恢复默认", color = PanelMuted, fontSize = 11.sp)
        }
        Spacer(modifier = Modifier.weight(1f))
        Button(
            onClick = onClose,
            colors = ButtonDefaults.buttonColors(
                containerColor = PanelAccent,
                contentColor = PanelAccentDark
            ),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)
        ) {
            Text("完成", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
