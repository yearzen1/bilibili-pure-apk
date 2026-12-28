package com.bilibili.pure.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.bilibili.pure.domain.model.HistoryItem
import com.bilibili.pure.domain.player.RecentVideo
import com.bilibili.pure.ui.common.*
import com.bilibili.pure.util.fixPic
import com.bilibili.pure.util.formatDuration
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onVideoClick: (bvid: String) -> Unit,
    loggedIn: Boolean,
    recent: List<RecentVideo>,
    clearRecent: () -> Unit,
    onLogin: () -> Unit,
    viewModel: HistoryViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = LocalViewModels.current)
) {
    val state by viewModel.uiState.collectAsState()
    val grid = rememberLazyGridState()
    val search = rememberAppBarSearchState()
    var showMenu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var local by remember(recent, loggedIn) { mutableStateOf(recent) }
    val query = search.query.trim()
    val filtered = remember(local, query) {
        local.filter { it.title.contains(query, true) || it.author.contains(query, true) }
    }

    LaunchedEffect(loggedIn) {
        if (loggedIn) {
            if (state.searchQuery != query) viewModel.setSearchQuery(query)
            if (query.isEmpty() && state.items.isEmpty() && !state.isLoading) viewModel.loadHistory()
        }
    }
    var previousQuery by remember { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (previousQuery != query) grid.scrollToItem(0)
        previousQuery = query
    }
    val nearBottom by remember {
        derivedStateOf {
            val layout = grid.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= 0 && last >= layout.totalItemsCount - 4
        }
    }
    LaunchedEffect(loggedIn, nearBottom, state.hasMore, state.isLoadingMore, state.error, state.items.size) {
        if (loggedIn && nearBottom && state.hasMore && !state.isLoadingMore && state.error == null) viewModel.loadMore()
    }
    fun stopSearch() {
        search.exit()
        if (loggedIn) viewModel.setSearchQuery("")
    }
    BackHandler(search.isSearching) { stopSearch() }

    val empty = if (loggedIn) state.items.isEmpty() else filtered.isEmpty()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                AppBarSearchTitle(search, "历史记录", "搜索历史记录", onSearch = {},
                    onQueryChange = { if (loggedIn) viewModel.setSearchQuery(it) })
            },
            navigationIcon = {
                if (search.isSearching) IconButton(onClick = ::stopSearch) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "退出搜索")
                }
            },
            actions = {
                AppBarSearchActions(search)
                if (!search.isSearching) Box {
                    IconButton(onClick = { showMenu = true }) { Icon(Icons.Outlined.MoreVert, "更多操作") }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        if (loggedIn) DropdownMenuItem(text = { Text("刷新历史记录") }, onClick = {
                            showMenu = false
                            viewModel.loadHistory()
                        }) else DropdownMenuItem(text = { Text("登录查看云端历史") }, onClick = {
                            showMenu = false
                            onLogin()
                        })
                        if (local.isNotEmpty()) DropdownMenuItem(text = { Text("清空本机最近观看") }, onClick = {
                            showMenu = false
                            confirmClear = true
                        })
                    }
                }
            }
        )
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when {
                loggedIn && state.isLoading && empty -> CircularProgressIndicator()
                loggedIn && state.error != null && empty ->
                    EmptyPanel(Icons.Outlined.History, "加载失败", state.error.orEmpty(), "重试") {
                        if (query.isEmpty()) viewModel.loadHistory() else viewModel.setSearchQuery(query)
                    }
                empty && query.isNotEmpty() ->
                    EmptyPanel(Icons.Outlined.History, "没有找到匹配的视频", "试试其他关键词", "退出搜索", ::stopSearch)
                empty -> EmptyPanel(Icons.Outlined.History, "暂无观看记录",
                    if (loggedIn) "看过的视频会显示在这里" else "本机保留最近观看的视频，登录后可查看云端历史",
                    if (loggedIn) "去搜索" else "去登录", if (loggedIn) onBack else onLogin)
                else -> {
                    val days = remember { HistoryDays() }
                    val remoteGroups = remember(state.items) { state.items.groupBy { days.label(it.viewAt) } }
                    val localGroups = remember(filtered) { filtered.groupBy { days.label(it.watchedAt) } }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(340.dp), state = grid, modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (loggedIn) {
                            remoteGroups.forEach { (day, entries) ->
                                dayLabel(day)
                                items(entries, key = { "${it.bvid}:${it.viewAt}" }) { video ->
                                    HistoryCard(video) { if (video.bvid.isNotBlank()) onVideoClick(video.bvid) }
                                }
                            }
                            if (state.error != null && state.hasMore) item(span = { GridItemSpan(maxLineSpan) }) {
                                TextButton(onClick = viewModel::loadMore) { Text("加载失败，点击重试") }
                            } else if (state.isLoadingMore) item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(24.dp))
                                }
                            }
                        } else {
                            localGroups.forEach { (day, entries) ->
                                dayLabel(day)
                                items(entries, key = { it.bvid }) { RecentRow(it, onVideoClick) }
                            }
                        }
                    }
                    ScrollToTopFab(grid)
                }
            }
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("清空本机最近观看") },
        text = { Text("清空后将移除本机的最近观看列表。云端历史和视频续播位置会保留。") },
        confirmButton = {
            TextButton(onClick = {
                clearRecent()
                local = emptyList()
                confirmClear = false
            }) { Text("清空", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
    )
}

private class HistoryDays {
    private val midnight = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    private val today = midnight.timeInMillis / 1000
    private val yesterday = midnight.apply { add(Calendar.DATE, -1) }.timeInMillis / 1000

    fun label(seconds: Long) = when {
        seconds >= today -> "今天"
        seconds >= yesterday -> "昨天"
        else -> "更早"
    }
}

private fun LazyGridScope.dayLabel(day: String) {
    item(key = "header:$day", span = { GridItemSpan(maxLineSpan) }) {
        Text(day, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun HistoryCard(item: HistoryItem, onClick: () -> Unit) {
    val duration = item.page?.duration?.takeIf { it > 0 } ?: item.duration
    val completed = item.progress == -1L || (duration > 0 && item.progress >= duration)
    val progress = if (completed) 1f else item.progress.toFloat() / duration.coerceAtLeast(1)
    val dateFormat = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
    DismissSelectionClickable(Modifier.fillMaxWidth(), onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(item.pic.orEmpty(), formatDuration(duration),
                Modifier.fillMaxWidth(.43f), progress)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SelectionContainer {
                    Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.owner.face.isNotBlank()) {
                        AsyncImage(fixPic(item.owner.face), null, Modifier.size(20.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                        Spacer(Modifier.width(6.dp))
                    }
                    SelectionContainer {
                        Text(item.owner.name, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (item.videos > 1) Text("P${item.page?.page ?: 1} ${item.page?.part.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (completed) "已看完" else "看到 " + formatDuration(item.progress),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (item.viewAt > 0) Text(dateFormat.format(Date(item.viewAt * 1000)),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
