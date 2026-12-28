package com.bilibili.pure.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.bilibili.pure.BuildConfig
import com.bilibili.pure.domain.player.RecentVideo
import com.bilibili.pure.domain.player.continuing
import com.bilibili.pure.ui.common.Brand
import com.bilibili.pure.ui.common.LocalViewModels
import com.bilibili.pure.ui.common.RecentRow
import com.bilibili.pure.ui.settings.FeedbackDialog

@Composable
fun ProfileScreen(
    recent: List<RecentVideo>,
    onVideo: (String) -> Unit,
    onLoginClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onFavoritesClick: () -> Unit = {},
    onFollowingClick: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLogout: () -> Unit = {},
    viewModel: ProfileViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = LocalViewModels.current)
) {
    val state by viewModel.state.collectAsState()
    val loggedIn = state.uid != null
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showFeedback by remember { mutableStateOf(false) }
    var justLoggedOut by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.refresh() }
    val next = if (justLoggedOut) null else recent.continuing().firstOrNull()
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 780.dp
        Column(Modifier.widthIn(max = if (wide) 980.dp else 580.dp).fillMaxWidth()
            .verticalScroll(rememberScrollState()).padding(horizontal = if (wide) 32.dp else 20.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("我的", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = onSettingsClick) { Icon(Icons.Outlined.Settings, "设置") }
            }
            val account: @Composable () -> Unit = {
                Column {
                    Row(
                        Modifier.fillMaxWidth().then(if (loggedIn) Modifier else Modifier.clickable(onClick = onLoginClick))
                            .padding(vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val avatar = Modifier.size(80.dp).clip(CircleShape).background(colors.primaryContainer)
                        val face = state.nav?.face
                        if (!face.isNullOrBlank()) {
                            AsyncImage(face, "头像", avatar, contentScale = ContentScale.Crop)
                        } else {
                            Icon(Icons.Outlined.Person, null, avatar.padding(16.dp), tint = colors.primary)
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (loggedIn) state.nav?.uname?.takeIf { it.isNotBlank() } ?: "我的账号" else "登录",
                                style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (loggedIn) colors.onSurface else colors.primary)
                            Spacer(Modifier.height(6.dp))
                            Text(if (loggedIn) "UID ${state.uid}" else "登录后同步收藏、关注和历史",
                                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                        if (!loggedIn) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                    }
                    state.stats?.let { stats ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly) {
                            Text("${stats.following} 关注", style = MaterialTheme.typography.titleSmall)
                            VerticalDivider(Modifier.height(18.dp))
                            Text("${stats.follower} 粉丝", style = MaterialTheme.typography.titleSmall)
                            state.folderCount?.let { count ->
                                VerticalDivider(Modifier.height(18.dp))
                                Text("${count} 收藏夹", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Shortcut(Icons.Outlined.StarBorder, "我的收藏", if (loggedIn) onFavoritesClick else onLoginClick)
                        Shortcut(Icons.Outlined.Person, "我的关注", if (loggedIn) onFollowingClick else onLoginClick)
                        Shortcut(Icons.Outlined.FileDownload, "离线缓存", onDownloadsClick)
                    }
                    HorizontalDivider()
                }
            }
            val details: @Composable () -> Unit = {
                Column {
                    if (next != null) {
                        Row(Modifier.fillMaxWidth().clickable(onClick = onHistoryClick).heightIn(min = 52.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("继续观看", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Text("全部历史", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                        }
                        RecentRow(next, onVideo)
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider()
                    } else {
                        ProfileRow(Icons.Outlined.History, "观看历史", onHistoryClick)
                    }
                    ProfileRow(Icons.Outlined.Settings, "设置", onSettingsClick)
                    ProfileRow(Icons.Outlined.Edit, "意见反馈") { showFeedback = true }
                    ProfileRow(Icons.Outlined.Info, "关于 BiliPure") { showAbout = true }
                    if (loggedIn) {
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = { showLogoutConfirm = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceVariant, contentColor = colors.primary)
                        ) { Text("退出登录") }
                    }
                }
            }
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    Box(Modifier.weight(1f)) { account() }
                    Box(Modifier.weight(1.1f)) { details() }
                }
            } else {
                account()
                details()
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showFeedback) FeedbackDialog { showFeedback = false }
    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Brand(compact = true) },
            text = { Text("版本 v${BuildConfig.VERSION_NAME}") },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("知道了") } }
        )
    }
    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("退出登录") },
            text = { Text("确定要退出登录吗？") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.logout()
                    onLogout()
                    justLoggedOut = true
                    showLogoutConfirm = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showLogoutConfirm = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun RowScope.Shortcut(icon: ImageVector, label: String, click: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = click).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ProfileRow(icon: ImageVector, label: String, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click).heightIn(min = 54.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null)
        Spacer(Modifier.width(16.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider()
}
