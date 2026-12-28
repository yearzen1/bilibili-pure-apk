package com.bilibili.pure.ui.downloads

import android.widget.Toast
import com.bilibili.pure.ui.common.LocalViewModels

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.bilibili.pure.ui.common.LocalSettings
import com.bilibili.pure.ui.common.LocalWifi
import com.bilibili.pure.domain.model.DownloadInfo
import com.bilibili.pure.ui.common.AppBarSearchActions
import com.bilibili.pure.ui.common.AppBarSearchTitle
import com.bilibili.pure.ui.common.Cover
import com.bilibili.pure.ui.common.EmptyPanel
import com.bilibili.pure.ui.common.DismissSelectionClickable
import com.bilibili.pure.ui.common.ScrollToTopFab
import com.bilibili.pure.ui.common.rememberAppBarSearchState
import com.bilibili.pure.util.formatDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onPlay: (bvid: String, cid: Long) -> Unit,
    onDetail: (bvid: String) -> Unit,
    viewModel: DownloadsViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = LocalViewModels.current)
) {
    val items by viewModel.items.collectAsState()
    val settings = LocalSettings.current
    val wifi = LocalWifi.current
    val context = LocalContext.current
    val searchState = rememberAppBarSearchState()
    val listState = rememberLazyGridState()
    val displayItems = filterDownloadItems(items, searchState.query)
    var confirmResume by remember { mutableStateOf<DownloadInfo?>(null) }
    var confirmDelete by remember { mutableStateOf<DownloadInfo?>(null) }
    var confirmDeleteGroup by remember { mutableStateOf<DownloadGroup?>(null) }
    var confirmClearCompleted by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf(false) }
    val all = items.flatMap { it.entries }
    val (completed, incomplete) = displayItems.partition { row ->
        row.entries.all { it.status == DownloadInfo.STATUS_COMPLETED }
    }
    val active = all.filter { it.status == DownloadInfo.STATUS_DOWNLOADING || it.status == DownloadInfo.STATUS_PENDING }
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    BackHandler(searchState.isSearching) {
        searchState.exit()
    }

    fun resume(download: DownloadInfo) {
        viewModel.resumeDownload(download)?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    fun requestResume(download: DownloadInfo) {
        if (settings.wifiOnlyDownload && !wifi.isConnected()) {
            confirmResume = download
        } else {
            resume(download)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { AppBarSearchTitle(searchState, "下载管理", "搜索下载视频", onSearch = {}) },
                navigationIcon = {
                    if (searchState.isSearching) IconButton(onClick = searchState::exit) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "退出搜索")
                    }
                },
                actions = {
                    if (items.isNotEmpty()) AppBarSearchActions(searchState)
                    if (!searchState.isSearching && items.isNotEmpty()) Box {
                        TextButton(onClick = { manage = true }) { Text("管理") }
                        DropdownMenu(expanded = manage, onDismissRequest = { manage = false }) {
                            DropdownMenuItem(text = { Text("全部暂停") }, enabled = active.isNotEmpty(),
                                onClick = {
                                    manage = false
                                    active.forEach(viewModel::pauseDownload)
                                })
                            DropdownMenuItem(text = { Text("清除已完成") },
                                enabled = all.any { it.status == DownloadInfo.STATUS_COMPLETED },
                                onClick = {
                                    manage = false
                                    confirmClearCompleted = true
                                })
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!searchState.isSearching) StorageSummary(all.sumOf { it.fileSize.coerceAtLeast(0) })
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    items.isEmpty() -> EmptyPanel(Icons.Outlined.FileDownload, "暂无下载",
                        "在视频详情页选择下载，就能离线观看", "去搜索", onBack)
                    displayItems.isEmpty() -> EmptyPanel(Icons.Outlined.FileDownload, "没有匹配的下载",
                        "试试其他视频标题或分集名称", "退出搜索", searchState::exit)
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(352.dp),
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            listOf(incomplete, completed).forEachIndexed { index, rows ->
                                if (rows.isEmpty()) return@forEachIndexed
                                item(key = "section_$index", span = { GridItemSpan(maxLineSpan) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text((if (index == 0) "下载中" else "已完成") + "  " + rows.size,
                                            style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        if (index == 0 && active.isNotEmpty() && !searchState.isSearching) {
                                            TextButton(onClick = { active.forEach(viewModel::pauseDownload) }) { Text("全部暂停") }
                                        }
                                    }
                                }
                                items(rows, key = { it.key }) { row ->
                                    val group = (row as? DownloadListItem.Group)?.group
                                    val expanded = group != null && expandedMap[group.bvid] == true
                                    Column {
                                        if (group != null) {
                                            GroupHeader(group, expanded,
                                                onToggle = { expandedMap[group.bvid] = !expanded },
                                                onDelete = { confirmDeleteGroup = group })
                                        }
                                        if (group == null || expanded) {
                                            row.entries.forEach { video ->
                                                key(video.id) {
                                                    DownloadItem(
                                                        video, grouped = group != null,
                                                        onPlay = { onPlay(video.bvid, video.cid) },
                                                        onDetail = { onDetail(video.bvid) },
                                                        onDelete = { confirmDelete = video },
                                                        onPause = { viewModel.pauseDownload(video) },
                                                        onResume = { requestResume(video) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        ScrollToTopFab(listState)
                    }
                }
            }
        }
    }

    confirmResume?.let { dl ->
        AlertDialog(
            onDismissRequest = { confirmResume = null },
            title = { Text("移动网络下载") },
            text = { Text("当前为移动网络，继续下载「${dl.title}」将消耗流量，是否继续？") },
            confirmButton = {
                TextButton(onClick = {
                    confirmResume = null
                    resume(dl)
                }) {
                    Text("继续")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmResume = null }) {
                    Text("取消")
                }
            }
        )
    }

    confirmDelete?.let { dl ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("删除下载") },
            text = { Text("确定要删除「${dl.title}」吗？") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    viewModel.deleteDownload(dl)
                }) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text("取消")
                }
            }
        )
    }

    confirmDeleteGroup?.let { g ->
        AlertDialog(
            onDismissRequest = { confirmDeleteGroup = null },
            title = { Text("删除下载") },
            text = { Text("确定要删除「${g.title}」的全部 ${g.downloads.size} 个分P吗？") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteGroup = null
                    viewModel.deleteGroup(g)
                }) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteGroup = null }) {
                    Text("取消")
                }
            }
        )
    }

    if (confirmClearCompleted) {
        AlertDialog(
            onDismissRequest = { confirmClearCompleted = false },
            title = { Text("清除已完成") },
            text = { Text("确定要删除所有已完成的下载吗？此操作不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearCompleted = false
                    viewModel.clearCompleted()
                }) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCompleted = false }) {
                    Text("取消")
                }
            }
        )
    }
}

private val DownloadListItem.entries: List<DownloadInfo>
    get() = when (this) {
        is DownloadListItem.Single -> listOf(download)
        is DownloadListItem.Group -> group.downloads
    }

private val DownloadListItem.key: String
    get() = when (this) {
        is DownloadListItem.Single -> download.id
        is DownloadListItem.Group -> "group_${group.bvid}"
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageSummary(downloaded: Long) {
    val context = LocalContext.current
    // 与下载目录在同一存储卷。空间不足或存储不可用时仍显示已记录的下载量。
    val free by produceState<Long?>(null, context, downloaded / (32L * 1024 * 1024)) {
        value = withContext(Dispatchers.IO) {
            context.getExternalFilesDir(null)?.usableSpace
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StorageMetric("下载已用", downloaded, Alignment.Start, Modifier.padding(end = 12.dp))
                free?.let { StorageMetric("可用空间", it, Alignment.End) }
            }
            free?.let {
                val fraction = downloaded.toFloat() / (downloaded + it).coerceAtLeast(1)
                LinearProgressIndicator(progress = { fraction },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    trackColor = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun StorageMetric(label: String, bytes: Long, alignment: Alignment.Horizontal, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val size = formatFileSize(bytes, "\u00a0")
    val value = buildAnnotatedString {
        append(size)
        val unitStart = size.indexOf('\u00a0') + 1
        if (unitStart > 0) {
            addStyle(SpanStyle(color = muted, fontSize = 12.sp, fontWeight = FontWeight.Normal), unitStart, length)
        }
    }
    Column(modifier, horizontalAlignment = alignment, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = muted)
        Text(value, color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp,
            lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun GroupHeader(group: DownloadGroup, expanded: Boolean, onToggle: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
        val done = group.downloads.count { it.status == DownloadInfo.STATUS_COMPLETED }
        Cover(group.cover, "${group.downloads.size} 集", Modifier.fillMaxWidth(.29f))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(group.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("已完成 $done / ${group.downloads.size}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onToggle) {
            Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                if (expanded) "收起" else "展开")
        }
        IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "删除全部", tint = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun DownloadItem(
    download: DownloadInfo,
    grouped: Boolean,
    onPlay: () -> Unit,
    onDetail: () -> Unit,
    onDelete: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit
) {
    val done = download.status == DownloadInfo.STATUS_COMPLETED
    val downloading = download.status == DownloadInfo.STATUS_DOWNLOADING
    val pending = download.status == DownloadInfo.STATUS_PENDING
    val failed = download.status == DownloadInfo.STATUS_FAILED
    val progress = (download.fileSize.toFloat() / download.totalSize.coerceAtLeast(1)).coerceIn(0f, 1f)
    var actions by remember { mutableStateOf(false) }
    DismissSelectionClickable(Modifier.fillMaxWidth(), onClick = if (done) onPlay else onDetail) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!grouped) {
                Cover(download.cover, if (download.durationSec > 0) formatDuration(download.durationSec) else "",
                    Modifier.fillMaxWidth(.35f))
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SelectionContainer {
                    Text(if (grouped) "P${download.page}  ${download.part}" else download.title,
                        style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val size = if (done || download.totalSize <= 0) formatFileSize(download.fileSize)
                    else formatFileSize(download.fileSize) + " / " + formatFileSize(download.totalSize)
                Text(listOf(download.qualityDesc, size).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!done) {
                    if (download.totalSize > 0) {
                        LinearProgressIndicator(progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            trackColor = MaterialTheme.colorScheme.outlineVariant)
                    }
                    val info = when {
                        failed -> "下载失败，点击重试"
                        pending -> "等待下载"
                        !downloading -> "已暂停"
                        download.speed > 0 -> listOfNotNull(formatSpeed(download.speed), remainingText(download)).joinToString(" · ")
                        else -> "下载中"
                    }
                    val percent = if (download.totalSize > 0) "${(progress * 100).toInt()}% · " else ""
                    Text(percent + info, style = MaterialTheme.typography.bodySmall,
                        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column {
                if (!done) {
                    IconButton(onClick = if (downloading || pending) onPause else onResume) {
                        when {
                            downloading || pending -> Icon(Icons.Default.Pause, "暂停")
                            failed -> Icon(Icons.Default.Refresh, "重试")
                            else -> Icon(Icons.Default.PlayArrow, "继续")
                        }
                    }
                }
                Box {
                    IconButton(onClick = { actions = true }) { Icon(Icons.Outlined.MoreVert, "更多操作") }
                    DropdownMenu(expanded = actions, onDismissRequest = { actions = false }) {
                        if (done) DropdownMenuItem(text = { Text("播放") }, onClick = { actions = false; onPlay() })
                        DropdownMenuItem(text = { Text("查看详情") }, onClick = { actions = false; onDetail() })
                        DropdownMenuItem(text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                            onClick = { actions = false; onDelete() })
                    }
                }
            }
        }
    }
}

internal fun formatFileSize(bytes: Long, separator: String = ""): String {
    if (bytes < 0) return "未知大小"
    return when {
        bytes < 1024 -> "$bytes${separator}B"
        bytes < 1024 * 1024 -> "%.1f".format(bytes / 1024.0) + separator + "KB"
        bytes < 1024 * 1024 * 1024 -> "%.1f".format(bytes / (1024.0 * 1024)) + separator + "MB"
        else -> "%.2f".format(bytes / (1024.0 * 1024 * 1024)) + separator + "GB"
    }
}

private fun formatSpeed(bytesPerSecond: Long): String {
    return when {
        bytesPerSecond < 1024 -> "${bytesPerSecond}B/s"
        bytesPerSecond < 1024 * 1024 -> "%.1fKB/s".format(bytesPerSecond / 1024.0)
        else -> "%.1fMB/s".format(bytesPerSecond / (1024.0 * 1024))
    }
}

private fun remainingText(download: DownloadInfo): String? {
    if (download.speed <= 0 || download.totalSize <= download.fileSize) return null
    val seconds = (download.totalSize - download.fileSize) / download.speed
    return com.bilibili.pure.domain.download.formatRemaining(seconds)
}
