package com.bilibili.pure.ui.settings

import com.bilibili.pure.domain.port.FabPosition

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.bilibili.pure.BuildConfig
import com.bilibili.pure.domain.player.RecentVideo
import com.bilibili.pure.ui.common.LocalSettings
import com.bilibili.pure.ui.common.LocalUpdateFlow
import com.bilibili.pure.ui.theme.THEME_DARK
import com.bilibili.pure.ui.theme.THEME_FOLLOW_SYSTEM
import com.bilibili.pure.ui.theme.THEME_LIGHT
import com.bilibili.pure.ui.theme.themeModeLabels
import com.bilibili.pure.ui.update.UpdateDialogs

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
    HorizontalDivider()
}

@Composable
private fun SettingsRow(title: String, value: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (value != null) {
            Text(value, Modifier.weight(1f), textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(8.dp))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider()
}

@Composable
internal fun ToggleRow(title: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).toggleable(checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, onCheckedChange = null)
    }
    HorizontalDivider()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit = {}, recent: List<RecentVideo> = emptyList()) {
    val settings = LocalSettings.current
    var wifiOnlyPlayback by remember { mutableStateOf(settings.wifiOnlyPlayback) }
    var wifiOnlyDownload by remember { mutableStateOf(settings.wifiOnlyDownload) }
    var keepScreenOn by remember { mutableStateOf(settings.keepScreenOnWhilePlaying) }
    val themeMode = settings.themeMode
    var themeDialogVisible by remember { mutableStateOf(false) }
    var fabDialogVisible by rememberSaveable { mutableStateOf(false) }
    val fabPositions = mapOf(
        FabPosition(leftHanded = false, centered = false) to "右下角",
        FabPosition(leftHanded = false, centered = true) to "右侧居中",
        FabPosition(leftHanded = true, centered = false) to "左下角",
        FabPosition(leftHanded = true, centered = true) to "左侧居中"
    )
    var themeSelected by remember { mutableStateOf(themeMode) }


    val scope = rememberCoroutineScope()
    val createUpdateFlow = LocalUpdateFlow.current
    val updateFlow = remember(scope, createUpdateFlow) { createUpdateFlow(scope) }

    var feedbackDialogVisible by remember { mutableStateOf(false) }
    var showDanmaku by rememberSaveable { mutableStateOf(false) }
    BackHandler(showDanmaku) { showDanmaku = false }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (showDanmaku) "弹幕设置" else "设置") },
                navigationIcon = {
                    IconButton(onClick = { if (showDanmaku) showDanmaku = false else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (showDanmaku) {
                DanmakuSettings(recent.firstOrNull()?.cover)
            } else {
                Column(Modifier.widthIn(max = 650.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                    SectionTitle("外观")
                    SettingsRow("主题模式", themeModeLabels[themeMode]) {
                        themeSelected = themeMode
                        themeDialogVisible = true
                    }
                    SettingsRow("悬浮按钮位置", fabPositions.getValue(settings.fabPosition)) {
                        fabDialogVisible = true
                    }
                    SectionTitle("播放与下载")
                    ToggleRow("仅 Wi-Fi 下播放", wifiOnlyPlayback) {
                        wifiOnlyPlayback = it
                        settings.wifiOnlyPlayback = it
                    }
                    ToggleRow("仅 Wi-Fi 下下载", wifiOnlyDownload) {
                        wifiOnlyDownload = it
                        settings.wifiOnlyDownload = it
                    }
                    ToggleRow("播放时保持亮屏", keepScreenOn) {
                        keepScreenOn = it
                        settings.keepScreenOnWhilePlaying = it
                    }
                    SettingsRow("弹幕设置") { showDanmaku = true }
                    SectionTitle("其他")
                    if (BuildConfig.APPLICATION_ID.endsWith(".preview")) {
                        Text("界面预览版  v${BuildConfig.VERSION_NAME}", Modifier.padding(vertical = 16.dp))
                    } else {
                        SettingsRow("检查更新", "v${BuildConfig.VERSION_NAME}") { updateFlow.startCheck() }
                    }
                    SettingsRow("意见反馈") { feedbackDialogVisible = true }
                }
            }
        }
    }
    if (feedbackDialogVisible) FeedbackDialog { feedbackDialogVisible = false }

    if (fabDialogVisible) {
        AlertDialog(
            onDismissRequest = { fabDialogVisible = false },
            title = { Text("悬浮按钮位置") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    fabPositions.forEach { (position, label) ->
                        val selected = settings.fabPosition == position
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                .selectable(selected, role = Role.RadioButton) {
                                    settings.fabPosition = position
                                    fabDialogVisible = false
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected, onClick = null)
                            Text(label, Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { fabDialogVisible = false }) { Text("取消") } }
        )
    }

    if (themeDialogVisible) {
        AlertDialog(
            onDismissRequest = { themeDialogVisible = false },
            title = { Text("主题模式") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    listOf(THEME_FOLLOW_SYSTEM, THEME_LIGHT, THEME_DARK).forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    themeSelected = mode
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themeSelected == mode,
                                onClick = { themeSelected = mode }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = themeModeLabels.getValue(mode),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    settings.themeMode = themeSelected
                    themeDialogVisible = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { themeDialogVisible = false }) { Text("取消") }
            }
        )
    }

    UpdateDialogs(updateFlow)
}

@Composable
internal fun FeedbackDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    var feedbackType by remember { mutableStateOf(FeedbackType.BUG) }
    var feedbackContent by remember { mutableStateOf("") }
    var feedbackContact by remember { mutableStateOf("") }

    fun sendFeedback() {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(FeedbackEmail.mailtoUri())).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(FeedbackEmail.RECIPIENT))
            putExtra(
                Intent.EXTRA_SUBJECT,
                FeedbackEmail.subject(feedbackType, BuildConfig.VERSION_NAME)
            )
            putExtra(
                Intent.EXTRA_TEXT,
                FeedbackEmail.body(
                    content = feedbackContent,
                    contact = feedbackContact,
                    version = BuildConfig.VERSION_NAME,
                    androidVersion = Build.VERSION.RELEASE,
                    deviceModel = Build.MODEL
                )
            )
        }
        try {
            context.startActivity(intent)
            onClose()
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "未找到邮件应用，无法发送反馈", Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = { onClose() },
        title = { Text("意见反馈") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                FeedbackType.entries.forEach { type ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { feedbackType = type }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = feedbackType == type,
                            onClick = { feedbackType = type }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(type.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = feedbackContent,
                    onValueChange = { feedbackContent = it },
                    label = { Text("反馈内容 *") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp),
                    minLines = 4,
                    maxLines = 8
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = feedbackContact,
                    onValueChange = { feedbackContact = it },
                    label = { Text("联系方式（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = FeedbackEmail.isValid(feedbackContent),
                onClick = { sendFeedback() }
            ) { Text("发送") }
        },
        dismissButton = {
            TextButton(onClick = { onClose() }) { Text("取消") }
        }
    )
}
