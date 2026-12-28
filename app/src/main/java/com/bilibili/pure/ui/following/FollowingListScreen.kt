package com.bilibili.pure.ui.following

import com.bilibili.pure.ui.common.LocalViewModels

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Clear
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.bilibili.pure.domain.model.FollowingItem
import com.bilibili.pure.ui.common.DismissSelectionClickable
import com.bilibili.pure.ui.common.ScrollToTopFab
import com.bilibili.pure.util.fixPic
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowingListScreen(
    onBack: () -> Unit = {},
    onUploaderClick: (mid: Long) -> Unit = {},
    viewModel: FollowingListViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = LocalViewModels.current)
) {
    val uiState by viewModel.uiState.collectAsState()
    val focusRequester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    var query by remember { mutableStateOf(uiState.searchQuery.orEmpty()) }
    val searchActive = query.isNotEmpty() || uiState.searchQuery != null

    fun exitSearch() {
        query = ""
        focus.clearFocus()
        if (uiState.searchQuery != null) {
            viewModel.clearSearch()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    BackHandler(searchActive) {
        exitSearch()
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("我的关注") },
                    navigationIcon = {
                        IconButton(onClick = { if (searchActive) exitSearch() else onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                        }
                    },
                    actions = {
                        IconButton(onClick = { focusRequester.requestFocus() }) {
                            Icon(Icons.Default.Search, "搜索")
                        }
                    }
                )
                val background = MaterialTheme.colorScheme.surfaceVariant
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                        .focusRequester(focusRequester),
                    placeholder = { Text("搜索已关注的 UP 主") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (searchActive) IconButton(onClick = ::exitSearch) { Icon(Icons.Default.Clear, "清除") }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = Color.Transparent, focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedContainerColor = background, focusedContainerColor = background
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        focus.clearFocus()
                        if (query.isBlank()) exitSearch() else viewModel.search(query)
                    })
                )
            }
        }
    ) { padding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            uiState.error != null -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("加载失败：${uiState.error}")
                        TextButton(onClick = viewModel::load) { Text("重试") }
                    }
                }
            }
            uiState.items.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (uiState.searchQuery != null) "未找到相关UP主" else "还没有关注任何UP主",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            else -> {
                FollowingList(
                    items = uiState.items,
                    loadingMore = uiState.loadingMore,
                    pageFailed = uiState.pageFailed,
                    hasMore = uiState.items.size < uiState.total,
                    onLoadMore = { viewModel.loadMore() },
                    onUploaderClick = onUploaderClick,
                    onUnfollow = { mid -> viewModel.unfollow(mid) },
                    modifier = Modifier.padding(padding)
                )
            }
        }
    }
}

@Composable
private fun FollowingList(
    items: List<FollowingItem>,
    loadingMore: Boolean,
    pageFailed: Boolean,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    onUploaderClick: (mid: Long) -> Unit,
    onUnfollow: (mid: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyGridState()
    val nearBottom by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 3
        }
    }

    LaunchedEffect(nearBottom, hasMore, loadingMore, pageFailed) {
        if (nearBottom && hasMore && !loadingMore && !pageFailed) {
            delay(500)
            if (hasMore && !loadingMore) {
                onLoadMore()
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(326.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items, key = { it.mid }) { item ->
                var showUnfollowConfirm by remember { mutableStateOf(false) }

                Column {
                    FollowingCard(
                        item = item,
                        onClick = { onUploaderClick(item.mid) },
                        onUnfollow = { showUnfollowConfirm = true }
                    )
                    HorizontalDivider(Modifier.padding(start = 68.dp))
                }

                if (showUnfollowConfirm) {
                    AlertDialog(
                        onDismissRequest = { showUnfollowConfirm = false },
                        title = { Text("取消关注") },
                        text = { Text("确定取消关注「${item.uname}」？") },
                        confirmButton = {
                            TextButton(onClick = {
                                onUnfollow(item.mid)
                                showUnfollowConfirm = false
                            }) {
                                Text("确定", color = MaterialTheme.colorScheme.error)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showUnfollowConfirm = false }) {
                                Text("取消")
                            }
                        }
                    )
                }
            }

            item(key = "bottom", span = { GridItemSpan(maxLineSpan) }) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when {
                        loadingMore -> CircularProgressIndicator(Modifier.size(24.dp))
                        hasMore -> TextButton(onClick = onLoadMore) {
                            Text(if (pageFailed) "加载失败，点击重试" else "加载更多", style = MaterialTheme.typography.bodySmall)
                        }
                        items.isNotEmpty() -> Text(
                            text = "共 ${items.size} 个关注",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        ScrollToTopFab(listState = listState)
    }
}

@Composable
private fun FollowingCard(
    item: FollowingItem,
    onClick: () -> Unit,
    onUnfollow: () -> Unit
) {
    DismissSelectionClickable(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = fixPic(item.face),
                contentDescription = item.uname,
                modifier = Modifier.size(56.dp).clip(CircleShape),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                SelectionContainer {
                    Text(
                        text = item.uname,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.sign.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    SelectionContainer {
                        Text(
                            text = item.sign,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(
                onClick = onUnfollow,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("已关注", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
