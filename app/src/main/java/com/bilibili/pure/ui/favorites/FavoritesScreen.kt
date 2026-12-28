package com.bilibili.pure.ui.favorites

import com.bilibili.pure.ui.common.LocalViewModels

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bilibili.pure.domain.model.SearchVideoItem
import com.bilibili.pure.domain.model.FavFolder
import com.bilibili.pure.domain.model.FavResourceItem
import com.bilibili.pure.ui.common.AppBarSearchActions
import com.bilibili.pure.ui.common.AppBarSearchTitle
import com.bilibili.pure.ui.common.CreateFolderDialog
import com.bilibili.pure.ui.common.Cover
import com.bilibili.pure.ui.common.EmptyPanel
import com.bilibili.pure.ui.common.gridColumns
import com.bilibili.pure.ui.common.ScrollToTopFab
import com.bilibili.pure.ui.common.swipeTabPair
import com.bilibili.pure.ui.common.VideoTile
import com.bilibili.pure.ui.common.rememberAppBarSearchState
import com.bilibili.pure.util.formatDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    onBack: () -> Unit,
    onVideoClick: (bvid: String) -> Unit,
    loggedIn: Boolean = true,
    onLogin: () -> Unit = {},
    viewModel: FavoritesViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = LocalViewModels.current)
) {
    val uiState by viewModel.uiState.collectAsState()
    val folderListState = rememberLazyGridState()
    val resourceListState = rememberLazyGridState()
    val searchState = rememberAppBarSearchState()
    val snackbarHostState = remember { SnackbarHostState() }
    var longPressFolder by remember { mutableStateOf<FavFolder?>(null) }

    val inFolder = uiState.selectedFolderId != null
    val searchActive = searchState.isSearching || uiState.searchKeyword != null
    val showTabs = loggedIn && uiState.folders.isNotEmpty() && !searchActive

    fun switchFolderTab() {
        if (inFolder) viewModel.backToFolders()
        else uiState.folders.firstOrNull()?.let(viewModel::selectFolder)
    }

    LaunchedEffect(loggedIn) {
        if (loggedIn) viewModel.loadFolders()
    }

    LaunchedEffect(uiState.searchKeyword, uiState.currentPage) {
        if (uiState.currentPage == 1) resourceListState.scrollToItem(0)
    }

    LaunchedEffect(uiState.opError) {
        uiState.opError?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearOpError()
        }
    }

    fun handleBack() {
        when {
            searchActive -> {
                searchState.exit()
                viewModel.clearFavSearch()
            }
            inFolder -> viewModel.backToFolders()
            else -> onBack()
        }
    }

    BackHandler(inFolder || searchActive) {
        handleBack()
    }

    val title = if (inFolder) uiState.selectedFolderTitle else "我的收藏"

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        AppBarSearchTitle(
                            state = searchState,
                            normalTitle = title,
                            placeholder = if (inFolder) "搜索收藏夹视频" else "搜索收藏夹",
                            onSearch = { query ->
                                if (query.isEmpty()) {
                                    viewModel.clearFavSearch()
                                } else {
                                    viewModel.searchFav(query)
                                }
                            }
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { handleBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        if (loggedIn) AppBarSearchActions(searchState)
                        if (loggedIn && !inFolder && !searchActive) {
                            IconButton(onClick = { viewModel.openCreateFolder() }) {
                                Icon(Icons.Default.Add, contentDescription = "新建收藏夹")
                            }
                        }
                    }
                )
                if (showTabs) {
                    val selectedIndex = if (inFolder) 1 else 0
                    ScrollableTabRow(selectedTabIndex = selectedIndex, edgePadding = 0.dp,
                        containerColor = MaterialTheme.colorScheme.surface) {
                        Tab(selected = !inFolder, onClick = { if (inFolder) switchFolderTab() },
                            text = { Text("收藏夹") })
                        Tab(selected = inFolder, onClick = {
                            if (!inFolder) switchFolderTab()
                        }, text = {
                            val folderTitle = if (inFolder) uiState.selectedFolderTitle else uiState.folders.first().title
                            Text(folderTitle, Modifier.widthIn(max = 190.dp), maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        })
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        val content = Modifier.padding(padding).fillMaxSize()
            .swipeTabPair(enabled = showTabs, second = inFolder, onSwitch = ::switchFolderTab)
        when {
            !loggedIn -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyPanel(Icons.Outlined.StarBorder, "我的收藏", "登录后可以查看和管理收藏夹", "去登录", onLogin)
            }
            inFolder -> {
                ResourceListView(
                    resources = uiState.resources,
                    isLoading = uiState.isLoadingResources,
                    isLoadingMore = uiState.isLoadingMore,
                    hasMore = uiState.hasMore,
                    error = uiState.error,
                    listState = resourceListState,
                    emptyText = if (uiState.searchKeyword != null) "未找到相关视频" else "收藏夹为空",
                    onLoadMore = { viewModel.loadMore() },
                    onVideoClick = onVideoClick,
                    modifier = content
                )
            }
            else -> {
                val displayFolders = filterFolders(uiState.folders, searchState.query)
                FolderListView(
                    folders = displayFolders,
                    isLoading = uiState.isLoadingFolders,
                    error = uiState.error,
                    covers = uiState.folderCovers,
                    listState = folderListState,
                    emptyText = if (uiState.folders.isNotEmpty() && displayFolders.isEmpty()) {
                        "未找到匹配的收藏夹"
                    } else {
                        "暂无收藏夹"
                    },
                    onFolderClick = {
                        searchState.exit()
                        viewModel.selectFolder(it)
                    },
                    onFolderLongClick = { longPressFolder = it },
                    modifier = content
                )
            }
        }
    }

    if (uiState.showCreateFolder) {
        CreateFolderDialog(
            creating = uiState.creatingFolder,
            onConfirm = { folderTitle, intro, privacy ->
                viewModel.createFavFolder(folderTitle, intro, privacy)
            },
            onDismiss = { viewModel.dismissCreateFolder() }
        )
    }

    longPressFolder?.let { folder ->
        FolderActionDialog(
            folder = folder,
            onEdit = {
                longPressFolder = null
                viewModel.startEditFolder(folder)
            },
            onDelete = {
                longPressFolder = null
                viewModel.openDeleteDialog(folder.id)
            },
            onDismiss = { longPressFolder = null }
        )
    }

    if (uiState.showEditFolder) {
        EditFolderDialog(
            title = uiState.editTitle,
            intro = uiState.editIntro,
            privacy = uiState.editPrivacy,
            saving = uiState.editingFolder,
            detailLoading = uiState.editDetailLoading,
            onTitleChange = { viewModel.updateEditTitle(it) },
            onIntroChange = { viewModel.updateEditIntro(it) },
            onPrivacyChange = { viewModel.updateEditPrivacy(it) },
            onConfirm = { viewModel.confirmEditFolder() },
            onDismiss = { viewModel.dismissEditFolder() }
        )
    }

    if (uiState.showDeleteDialog) {
        FolderDeleteDialog(
            folders = uiState.folders,
            selectedIds = uiState.deleteSelectedIds,
            deleting = uiState.deletingFolders,
            onToggle = { viewModel.toggleDeleteSelection(it) },
            onSelectAll = { viewModel.toggleSelectAllFolders() },
            onConfirm = { viewModel.confirmDeleteFolders() },
            onDismiss = { viewModel.dismissDeleteDialog() }
        )
    }
}

@Composable
private fun FolderListView(
    folders: List<FavFolder>,
    isLoading: Boolean,
    error: String?,
    covers: Map<Long, String>,
    listState: LazyGridState,
    emptyText: String = "暂无收藏夹",
    onFolderClick: (FavFolder) -> Unit,
    onFolderLongClick: (FavFolder) -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        isLoading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        error != null -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("加载失败：$error")
            }
        }
        folders.isEmpty() -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(emptyText)
            }
        }
        else -> {
            BoxWithConstraints(modifier = modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumns(maxWidth.value.toInt(), LocalDensity.current.fontScale)),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(folders, key = { it.id }) { folder ->
                        FolderCard(
                            folder = folder,
                            coverUrl = covers[folder.id] ?: folder.cover,
                            onClick = { onFolderClick(folder) },
                            onLongClick = { onFolderLongClick(folder) }
                        )
                    }
                }
                ScrollToTopFab(listState = listState)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCard(
    folder: FavFolder,
    coverUrl: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClickLabel = "管理收藏夹", onLongClick = onLongClick),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val layer = RoundedCornerShape(12.dp)
            Box(Modifier.fillMaxWidth(.82f).height(28.dp).background(MaterialTheme.colorScheme.outlineVariant, layer))
            Box(Modifier.padding(top = 5.dp).fillMaxWidth(.92f).height(28.dp)
                .background(MaterialTheme.colorScheme.outline.copy(alpha = .42f), layer))
            if (!coverUrl.isNullOrBlank()) {
                Cover(coverUrl, "${folder.mediaCount} 个内容", Modifier.padding(top = 10.dp).fillMaxWidth())
            } else {
                Box(Modifier.padding(top = 10.dp).fillMaxWidth().aspectRatio(16f / 9).clip(layer)
                    .background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Folder, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Text(folder.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val isPrivate = privacyFromAttr(folder.attr) == 1
            Icon(if (isPrivate) Icons.Default.Lock else Icons.Default.LockOpen, null,
                Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${privacyLabel(folder.attr)} · ${folder.mediaCount} 个内容",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ResourceListView(
    resources: List<FavResourceItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    error: String?,
    listState: LazyGridState,
    emptyText: String = "收藏夹为空",
    onLoadMore: () -> Unit,
    onVideoClick: (bvid: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val nearBottom by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 3
        }
    }

    LaunchedEffect(nearBottom, hasMore, isLoadingMore, error) {
        if (nearBottom && hasMore && !isLoadingMore && error == null) {
            onLoadMore()
        }
    }

    when {
        isLoading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        error != null && resources.isEmpty() -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("加载失败：$error")
            }
        }
        resources.isEmpty() -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(emptyText)
            }
        }
        else -> {
            BoxWithConstraints(modifier = modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumns(maxWidth.value.toInt(), LocalDensity.current.fontScale)),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "已加载 ${resources.size} 个视频",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    items(resources, key = { it.id }) { item ->
                        ResourceCard(item = item, onClick = {
                            if (item.bvid.isNotEmpty()) onVideoClick(item.bvid)
                        })
                    }
                    if (error != null && hasMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) { TextButton(onClick = onLoadMore) { Text("加载失败，点击重试") } }
                    } else if (isLoadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                    if (!hasMore && resources.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "已全部加载",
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
    }
}

@Composable
private fun ResourceCard(item: FavResourceItem, onClick: () -> Unit) {
    val video = SearchVideoItem(
        bvid = item.bvid, aid = item.aid, title = item.title, pic = item.cover,
        author = item.upper.name, authorId = item.upper.mid, authorAvatar = item.upper.face,
        playCount = item.cntInfo?.play ?: 0, danmakuCount = item.cntInfo?.danmaku ?: 0,
        pubdate = item.pubtime, duration = if (item.duration > 0) formatDuration(item.duration) else "",
        description = ""
    )
    VideoTile(video, progress = 0f, showDate = true, onClick = onClick)
}

@Composable
private fun FolderActionDialog(
    folder: FavFolder,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(folder.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("修改收藏夹", modifier = Modifier.fillMaxWidth())
                }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("删除收藏夹", modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun EditFolderDialog(
    title: String,
    intro: String,
    privacy: Int,
    saving: Boolean,
    detailLoading: Boolean,
    onTitleChange: (String) -> Unit,
    onIntroChange: (String) -> Unit,
    onPrivacyChange: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("修改收藏夹") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    label = { Text("标题") },
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = intro,
                    onValueChange = onIntroChange,
                    label = { Text("简介（可选）") },
                    enabled = !saving && !detailLoading,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("私密收藏夹", modifier = Modifier.weight(1f))
                    Switch(
                        checked = privacy == 1,
                        onCheckedChange = { onPrivacyChange(if (it) 1 else 0) },
                        enabled = !saving
                    )
                }
                when {
                    detailLoading -> Text(
                        text = "加载中…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    saving -> Text(
                        text = "保存中…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = title.isNotBlank() && !saving && !detailLoading
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun FolderDeleteDialog(
    folders: List<FavFolder>,
    selectedIds: Set<Long>,
    deleting: Boolean,
    onToggle: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val allSelected = folders.isNotEmpty() && selectedIds.containsAll(folders.map { it.id })

    AlertDialog(
        onDismissRequest = { if (!deleting) onDismiss() },
        title = { Text("删除收藏夹") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "已选 ${selectedIds.size}/${folders.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onSelectAll, enabled = !deleting && folders.isNotEmpty()) {
                        Text(if (allSelected) "清空" else "全选")
                    }
                }
                Text(
                    text = "删除后视频将从该收藏夹移除",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    items(folders, key = { it.id }) { folder ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !deleting) { onToggle(folder.id) }
                        ) {
                            Checkbox(
                                checked = folder.id in selectedIds,
                                onCheckedChange = { onToggle(folder.id) },
                                enabled = !deleting
                            )
                            Text(
                                text = folder.title,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${folder.mediaCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = selectedIds.isNotEmpty() && !deleting,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(if (deleting) "删除中…" else "删除(${selectedIds.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !deleting) {
                Text("取消")
            }
        }
    )
}
