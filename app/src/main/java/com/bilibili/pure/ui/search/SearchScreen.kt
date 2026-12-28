package com.bilibili.pure.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bilibili.pure.domain.player.RecentVideo
import com.bilibili.pure.domain.player.continuing
import com.bilibili.pure.ui.common.*

@Composable
fun SearchScreen(
    onVideoClick: (String) -> Unit,
    recent: List<RecentVideo>,
    onSettings: () -> Unit,
    onProfile: () -> Unit,
    viewModel: SearchViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = LocalViewModels.current)
) {
    val state by viewModel.uiState.collectAsState()
    val grid = key(state.submittedQuery, state.sortBy, state.duration) { rememberLazyGridState() }
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    val submitted = state.submittedQuery.isNotEmpty()
    val home = !editing && !submitted
    fun submit(value: String) {
        if (value.isBlank()) {
            requester.requestFocus()
            return
        }
        focus.clearFocus()
        viewModel.searchFromHistory(value.trim())
    }
    fun back() {
        if (editing) {
            focus.clearFocus()
            viewModel.onQueryChange(state.submittedQuery)
        } else viewModel.clearResults()
    }
    BackHandler(editing || submitted) { back() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tall = maxHeight >= 480.dp
        val wide = maxWidth >= 520.dp
        val roomy = maxWidth >= 740.dp
        val inset = if (wide) 20.dp else 12.dp
        val showDate = maxWidth >= 785.dp && LocalDensity.current.fontScale <= 1.1f
        val columns = gridColumns(maxWidth.value.toInt(), LocalDensity.current.fontScale)
        Column(Modifier.fillMaxSize()) {
            if (home) {
                Box(Modifier.fillMaxWidth().padding(end = 8.dp), contentAlignment = Alignment.CenterEnd) {
                    IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, "设置") }
                }
                Box(Modifier.fillMaxWidth().padding(top = if (!tall) 0.dp else if (wide) 36.dp else 10.dp, bottom = if (tall) 34.dp else 12.dp),
                    contentAlignment = Alignment.Center) { Brand() }
            }
            Row(Modifier.align(Alignment.CenterHorizontally).widthIn(max = if (home) 732.dp else 1600.dp)
                .fillMaxWidth().padding(start = if (home || wide) inset else 0.dp, end = inset, top = 6.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (!home) {
                    if (roomy && LocalDensity.current.fontScale <= 1.3f) {
                        Box(Modifier.clickable { focus.clearFocus(); viewModel.clearResults() }.padding(end = 32.dp)) {
                            Brand(compact = true)
                        }
                    } else IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
                }
                Row(Modifier.weight(1f).clip(RoundedCornerShape(17.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant).padding(start = 13.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    BasicTextField(
                        value = state.query, onValueChange = viewModel::onQueryChange, singleLine = true,
                        modifier = Modifier.weight(1f).padding(start = 8.dp).focusRequester(requester)
                            .onFocusChanged { editing = it.isFocused },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit(state.query) }),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        decorationBox = { input ->
                            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                                if (state.query.isEmpty()) Text("搜索视频、UP主", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                input()
                            }
                        }
                    )
                    if (state.query.isNotEmpty()) IconButton(onClick = {
                        viewModel.clearResults()
                        requester.requestFocus()
                    }, modifier = Modifier.width(38.dp)) { Icon(Icons.Outlined.Close, "清除", Modifier.size(20.dp)) }
                    Button(onClick = { submit(state.query) }, modifier = Modifier.heightIn(min = 46.dp),
                        shape = RoundedCornerShape(15.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
                        Text("搜索", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                if (!home && wide) {
                    Spacer(Modifier.width(12.dp))
                    IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, "设置") }
                    IconButton(onClick = onProfile) { Icon(Icons.Outlined.AccountCircle, "我的", Modifier.size(30.dp)) }
                }
            }
            if (!home && wide) HorizontalDivider()
            when {
                editing -> Suggestions(state, recent, ::submit, viewModel::onQueryChange, viewModel::removeFromHistory)
                home -> SearchHome(state.searchHistory, recent, ::submit, onVideoClick, viewModel::clearHistory)
                else -> {
                    if (wide && tall) Row(Modifier.padding(start = inset, top = 16.dp, end = inset),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("搜索结果", style = MaterialTheme.typography.titleLarge)
                        Text(state.submittedQuery, Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SearchOptions(state, wide, viewModel::setSortBy, viewModel::setDuration)
                    when {
                        state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        state.results.isEmpty() && state.error != null -> EmptyPanel(Icons.Outlined.CloudOff,
                            "搜索失败", state.error.orEmpty(), "重试", viewModel::search)
                        state.results.isEmpty() -> EmptyPanel(Icons.Outlined.SearchOff, "没有找到相关视频", "试试其他关键词或时长")
                        else -> key(state.submittedQuery, state.sortBy, state.duration) {
                            Results(state, grid, recent, columns, inset, showDate, viewModel, onVideoClick)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchHome(
    history: List<String>, recent: List<RecentVideo>, search: (String) -> Unit,
    onVideo: (String) -> Unit, clear: () -> Unit
) {
    var confirm by remember { mutableStateOf(false) }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("清空搜索历史？") },
        confirmButton = { TextButton(onClick = { clear(); confirm = false }) { Text("清空") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } })
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 732.dp).fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
            if (history.isNotEmpty()) item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("搜索历史", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { confirm = true }) { Icon(Icons.Outlined.DeleteOutline, "清空搜索历史") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    history.forEach { query ->
                        Text(query, Modifier.clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { search(query) }.padding(horizontal = 14.dp, vertical = 9.dp),
                            style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            val unfinished = recent.continuing()
            if (unfinished.isNotEmpty()) item {
                Text("继续观看", Modifier.padding(top = 30.dp, bottom = 10.dp), style = MaterialTheme.typography.titleLarge)
            }
            items(unfinished, key = { it.bvid }) { RecentRow(it, onVideo) }
        }
    }
}

internal fun searchHints(state: SearchUiState, recent: List<RecentVideo>): List<String> {
    val query = state.query.trim()
    if (query.isEmpty()) return state.searchHistory
    return (state.searchHistory + recent.map { it.title } + state.results.map { it.title })
        .filter { it.contains(query, ignoreCase = true) }.distinct().take(8)
}

@Composable
private fun Suggestions(
    state: SearchUiState, recent: List<RecentVideo>, submit: (String) -> Unit,
    fill: (String) -> Unit, remove: (String) -> Unit
) {
    val query = state.query.trim()
    val hints = remember(state, recent) { searchHints(state, recent) }
    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp)) {
        if (query.isNotBlank() && query !in hints) item {
            Suggestion(query, query, { submit(query) }, null, null)
        }
        items(hints, key = { it }) { hint ->
            Suggestion(hint, query, { submit(hint) }, { fill(hint) },
                if (hint in state.searchHistory) ({ remove(hint) }) else null)
        }
    }
}

@Composable
private fun Suggestion(value: String, query: String, click: () -> Unit, fill: (() -> Unit)?, remove: (() -> Unit)?) {
    val accent = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().clickable(onClick = click).heightIn(min = 55.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(if (query.isEmpty()) Icons.Outlined.History else Icons.Outlined.Search, null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
        Text(buildAnnotatedString {
            append(value)
            val index = value.indexOf(query, ignoreCase = true)
            if (index >= 0 && query.isNotBlank()) addStyle(SpanStyle(color = accent), index, index + query.length)
        }, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (remove != null) IconButton(onClick = remove) { Icon(Icons.Outlined.Close, "删除搜索记录", Modifier.size(18.dp)) }
        if (fill != null) IconButton(onClick = fill) { Icon(Icons.Outlined.NorthWest, "填入搜索框", Modifier.size(18.dp)) }
    }
    HorizontalDivider()
}

private val durations = listOf("全部时长", "10 分钟以内", "10–30 分钟", "30–60 分钟", "60 分钟以上")

@Composable
private fun SearchOptions(state: SearchUiState, wide: Boolean, select: (SearchSortOption) -> Unit, filter: (Int) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(state.sortBy) {
        val index = SearchSort.options.indexOf(state.sortBy)
        if (index >= 0) list.animateScrollToItem(index)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = if (wide) 20.dp else 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        LazyRow(Modifier.weight(1f), state = list, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(SearchSort.options, key = { it.value }) { option ->
                val active = state.sortBy == option
                val colors = MaterialTheme.colorScheme
                Column(Modifier.clip(RoundedCornerShape(11.dp)).clickable { select(option) },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(option.label, Modifier.background(when {
                        !wide -> colors.surface
                        active -> colors.primaryContainer
                        else -> colors.surfaceVariant
                    }).padding(horizontal = if (wide) 15.dp else 8.dp, vertical = 9.dp),
                        color = if (active) colors.primary else colors.onSurface,
                        style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    if (!wide && active) Box(Modifier.size(32.dp, 3.dp).background(colors.primary, RoundedCornerShape(2.dp)))
                }
            }
        }
        Box {
            val active = state.duration != 0
            TextButton(onClick = { choosing = true }, contentPadding = PaddingValues(horizontal = 7.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface)) {
                Icon(Icons.Outlined.Tune, "时长筛选", Modifier.size(21.dp))
                if (wide) Text(if (active) durations[state.duration] else "筛选", Modifier.padding(start = 5.dp))
            }
            DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                durations.forEachIndexed { index, label ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { choosing = false; filter(index) },
                        trailingIcon = { if (state.duration == index) Icon(Icons.Outlined.Check, "已选择") })
                }
            }
        }
    }
}

@Composable
private fun Results(
    state: SearchUiState, grid: LazyGridState, recent: List<RecentVideo>,
    columns: Int, inset: androidx.compose.ui.unit.Dp, showDate: Boolean, viewModel: SearchViewModel, onVideoClick: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val nearEnd by remember(grid, columns) {
        derivedStateOf {
            val info = grid.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= 0 && last >= info.totalItemsCount - columns * 2
        }
    }
    LaunchedEffect(nearEnd, state.currentPage, state.error) {
        if (nearEnd && state.hasMore && !state.isLoadingMore && state.error == null) viewModel.loadMore()
    }
    val progress = remember(recent) { recent.associate { it.bvid to it.progress.toFloat() / it.duration.coerceAtLeast(1L) } }
    Box(Modifier.fillMaxSize()
        .pointerInput(viewModel) {
        awaitPointerEventScope {
            var dragStartX = 0f
            var dragStartY = 0f
            var consuming = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull() ?: continue
                when (event.type) {
                    PointerEventType.Press -> {
                        consuming = false
                        dragStartX = change.position.x
                        dragStartY = change.position.y
                    }
                    PointerEventType.Move -> {
                        if (!consuming) {
                            val dx = change.position.x - dragStartX
                            val dy = change.position.y - dragStartY
                            if (abs(dx) > abs(dy) * 2 && abs(dx) > viewConfiguration.touchSlop * 2) {
                                consuming = true
                                scope.launch {
                                    if (dx > 0) viewModel.prevSort()
                                    else viewModel.nextSort()
                                }
                            }
                        }
                        if (consuming) change.consume()
                    }
                    else -> {}
                }
            }
        }
    }) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns), state = grid, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = inset, end = inset, top = 5.dp, bottom = 30.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            items(state.results, key = { it.bvid }) { item ->
                VideoTile(item, progress[item.bvid] ?: 0f, showDate) { onVideoClick(item.bvid) }
            }
            if (state.error != null && state.hasMore) item(span = { GridItemSpan(maxLineSpan) }) {
                TextButton(onClick = viewModel::loadMore) { Text("加载失败，点击重试") }
            } else if (state.isLoadingMore) item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(22.dp))
                }
            }
        }
        ScrollToTopFab(grid, threshold = columns * 2)
    }
}
