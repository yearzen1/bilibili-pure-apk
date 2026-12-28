package com.bilibili.pure.ui.channel

import com.bilibili.pure.ui.common.LocalViewModels

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.bilibili.pure.domain.model.SeasonArchiveItem
import com.bilibili.pure.domain.model.SeasonSummary
import com.bilibili.pure.domain.model.SpaceAccInfo
import com.bilibili.pure.domain.model.UserCardData
import com.bilibili.pure.ui.common.ScrollToTopFab
import com.bilibili.pure.ui.common.swipeTabPair
import com.bilibili.pure.ui.detail.FollowAction
import com.bilibili.pure.ui.detail.followActionForClick
import com.bilibili.pure.ui.detail.followButtonLabel
import com.bilibili.pure.util.fixPic
import com.bilibili.pure.util.formatCount
import com.bilibili.pure.util.formatDuration
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(
    mid: Long,
    onBack: () -> Unit,
    onVideoClick: (bvid: String) -> Unit,
    viewModel: ChannelViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = LocalViewModels.current)
) {
    val uiState by viewModel.uiState.collectAsState()
    var isSearching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showUnfollowConfirm by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(mid) {
        viewModel.load(mid)
    }

    LaunchedEffect(isSearching) {
        if (isSearching) {
            searchQuery = ""
            delay(200)
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    val inSeason = uiState.viewMode == ChannelViewMode.SEASON_DETAIL
    val inSearch = isSearching || uiState.viewMode == ChannelViewMode.SEARCH

    BackHandler(enabled = inSeason || inSearch) {
        when {
            inSearch -> {
                isSearching = false
                viewModel.clearSearch()
            }
            inSeason -> viewModel.backFromSeason()
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    IconButton(onClick = {
                        when {
                            inSearch -> {
                                isSearching = false
                                viewModel.clearSearch()
                            }
                            inSeason -> viewModel.backFromSeason()
                            else -> onBack()
                        }
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isSearching) "取消" else "返回"
                        )
                    }
                },
                title = {
                    if (isSearching) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                            placeholder = { Text("搜索UP主视频/合集") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = Color.Transparent,
                                focusedBorderColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedContainerColor = Color.Transparent,
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (searchQuery.isNotBlank()) {
                                        isSearching = false
                                        keyboardController?.hide()
                                        viewModel.search(searchQuery.trim())
                                    }
                                }
                            ),
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Clear, contentDescription = "清除")
                                    }
                                }
                            }
                        )
                    } else if (inSeason) {
                        Text(uiState.seasonMeta?.name ?: "合集")
                    } else if (uiState.viewMode == ChannelViewMode.SEARCH) {
                        Text("搜索结果")
                    } else {
                        Text("UP 主主页")
                    }
                },
                actions = {
                    if (!isSearching) {
                        IconButton(onClick = { isSearching = true }) {
                            Icon(Icons.Default.Search, contentDescription = "搜索")
                        }
                    }
                }
            )
        }
    ) { padding ->
        val listState = rememberLazyGridState()
        val mode = uiState.viewMode to uiState.searchKeyword
        var previousMode by remember { mutableStateOf(mode) }
        LaunchedEffect(mode) {
            if (previousMode != mode) listState.scrollToItem(0)
            previousMode = mode
        }
        val seasons = uiState.viewMode == ChannelViewMode.SEASONS
        Box(modifier = Modifier.fillMaxSize().padding(padding)
            .swipeTabPair(enabled = !inSearch && !inSeason, second = seasons) {
                viewModel.switchMode(if (seasons) ChannelViewMode.VIDEOS else ChannelViewMode.SEASONS)
            }) {
            ChannelBody(
                uiState = uiState,
                onVideoClick = onVideoClick,
                onSeasonClick = { seasonId, firstBvid -> viewModel.openSeason(seasonId, firstBvid) },
                onSwitchMode = { mode -> viewModel.switchMode(mode) },
                onLoadMore = { viewModel.loadMore() },
                onToggleFollow = {
                    when (followActionForClick(uiState.isFollowed)) {
                        FollowAction.Follow -> viewModel.toggleFollow()
                        FollowAction.ConfirmUnfollow -> showUnfollowConfirm = true
                    }
                },
                listState = listState,
                retry = { viewModel.load(mid) },
                modifier = Modifier.fillMaxSize()
            )
            ScrollToTopFab(listState = listState)
        }
    }

    if (showUnfollowConfirm) {
        val upName = uiState.spaceAccInfo?.name ?: ""
        AlertDialog(
            onDismissRequest = { showUnfollowConfirm = false },
            title = { Text("取消关注") },
            text = { Text("确定取消关注「$upName」？") },
            confirmButton = {
                TextButton(onClick = {
                    showUnfollowConfirm = false
                    viewModel.toggleFollow()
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

@Composable
internal fun ChannelBody(
    uiState: ChannelUiState,
    onVideoClick: (bvid: String) -> Unit,
    onSeasonClick: (seasonId: Long, firstBvid: String?) -> Unit,
    onSwitchMode: (ChannelViewMode) -> Unit,
    onLoadMore: () -> Unit,
    onToggleFollow: () -> Unit,
    listState: LazyGridState,
    retry: () -> Unit,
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

    LaunchedEffect(nearBottom, uiState.hasMore, uiState.loadingMore, uiState.viewMode, uiState.pageFailed) {
        if (uiState.viewMode == ChannelViewMode.VIDEOS && nearBottom && uiState.hasMore &&
            !uiState.loadingMore && !uiState.pageFailed) {
            delay(500)
            if (uiState.hasMore && !uiState.loadingMore) {
                onLoadMore()
            }
        }
    }

    val seasonsSelected = uiState.viewMode == ChannelViewMode.SEASONS ||
            uiState.viewMode == ChannelViewMode.SEASON_DETAIL

    LazyVerticalGrid(
        columns = GridCells.Adaptive(346.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.spaceAccInfo != null) {
            item(key = "up_info", span = { GridItemSpan(maxLineSpan) }) {
                UpInfoCard(
                    spaceAccInfo = uiState.spaceAccInfo,
                    cover = uiState.videos.firstOrNull()?.pic,
                    card = uiState.userCard,
                    isLoggedIn = uiState.isLoggedIn,
                    isFollowed = uiState.isFollowed,
                    isTogglingFollow = uiState.isTogglingFollow,
                    followStatusLoading = uiState.followStatusLoading,
                    onToggleFollow = onToggleFollow
                )
            }
        }

        if (uiState.viewMode == ChannelViewMode.VIDEOS || uiState.viewMode == ChannelViewMode.SEASONS) {
            item(key = "mode_tabs", span = { GridItemSpan(maxLineSpan) }) {
                ScrollableTabRow(selectedTabIndex = if (seasonsSelected) 1 else 0, edgePadding = 0.dp,
                    containerColor = MaterialTheme.colorScheme.surface) {
                    Tab(!seasonsSelected, onClick = { onSwitchMode(ChannelViewMode.VIDEOS) }, text = { Text("投稿") })
                    Tab(seasonsSelected, onClick = { onSwitchMode(ChannelViewMode.SEASONS) }, text = { Text("合集") })
                }
            }
        }

        when (uiState.viewMode) {
            ChannelViewMode.VIDEOS -> {
                if (uiState.videos.isEmpty()) {
                    item(key = "video_status", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            when {
                                uiState.isLoading -> CircularProgressIndicator()
                                uiState.error != null -> TextButton(onClick = retry) { Text("加载失败，点击重试") }
                                else -> Text("暂无投稿", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                items(uiState.videos, key = { it.bvid }) { video ->
                    ChannelVideoCard(video = video, onClick = { onVideoClick(video.bvid) })
                }
                item(key = "vbottom", span = { GridItemSpan(maxLineSpan) }) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        when {
                            uiState.loadingMore -> CircularProgressIndicator(Modifier.size(24.dp))
                            uiState.hasMore -> TextButton(onClick = onLoadMore) {
                                Text(if (uiState.pageFailed) "加载失败，点击重试" else "加载更多", style = MaterialTheme.typography.bodySmall)
                            }
                            uiState.videos.isNotEmpty() -> Text(
                                text = "已全部加载",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            ChannelViewMode.SEASONS -> {
                if (uiState.isLoadingSeasons) {
                    item(key = "sloading", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp))
                        }
                    }
                } else if (uiState.seasonError != null) {
                    item(key = "serror", span = { GridItemSpan(maxLineSpan) }) {
                        Text("合集加载失败：${uiState.seasonError}")
                    }
                } else if (uiState.seasons.isEmpty()) {
                    item(key = "sempty", span = { GridItemSpan(maxLineSpan) }) {
                        Text("该UP主暂无合集", style = MaterialTheme.typography.bodyLarge)
                    }
                } else {
                    item(key = "sheader", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "共 ${uiState.seasons.size} 个合集",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    items(uiState.seasons, key = { it.meta?.seasonId ?: it.hashCode() }) { season ->
                        SeasonCard(season = season, onClick = {
                            season.meta?.seasonId?.let { id ->
                                onSeasonClick(id, season.archives?.firstOrNull()?.bvid)
                            }
                        })
                    }
                }
            }

            ChannelViewMode.SEASON_DETAIL -> {
                if (uiState.isLoadingSeason) {
                    item(key = "sdloading", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp))
                        }
                    }
                } else if (uiState.seasonError != null) {
                    item(key = "sderror", span = { GridItemSpan(maxLineSpan) }) {
                        Text("加载失败：${uiState.seasonError}")
                    }
                } else if (uiState.seasonVideos.isEmpty()) {
                    item(key = "sdempty", span = { GridItemSpan(maxLineSpan) }) {
                        Text("该合集暂无视频", style = MaterialTheme.typography.bodyLarge)
                    }
                } else {
                    item(key = "sdheader", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "共 ${uiState.seasonMeta?.total ?: uiState.seasonVideos.size} 个视频",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    items(uiState.seasonVideos, key = { it.bvid }) { item ->
                        SeasonVideoRow(item = item, onClick = { onVideoClick(item.bvid) })
                    }
                }
            }

            ChannelViewMode.SEARCH -> {
                if (uiState.searching) {
                    item(key = "schloading", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp))
                        }
                    }
                } else {
                    if (uiState.searchSeasons.isNotEmpty()) {
                        item(key = "sch_s_header", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "合集 (${uiState.searchSeasons.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        items(uiState.searchSeasons, key = { "s_${it.meta?.seasonId ?: it.hashCode()}" }) { season ->
                            SeasonCard(season = season, onClick = {
                                season.meta?.seasonId?.let { id ->
                                    onSeasonClick(id, season.archives?.firstOrNull()?.bvid)
                                }
                            })
                        }
                    }
                    if (uiState.searchVideos.isNotEmpty()) {
                        item(key = "sch_v_header", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "视频 (${uiState.searchVideos.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        items(uiState.searchVideos, key = { "v_${it.bvid}" }) { video ->
                            ChannelVideoCard(video = video, onClick = { onVideoClick(video.bvid) })
                        }
                    }
                    if (uiState.searchSeasons.isEmpty() && uiState.searchVideos.isEmpty()) {
                        item(key = "schempty", span = { GridItemSpan(maxLineSpan) }) {
                            Text(uiState.seasonError ?: "未找到相关内容", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun UpInfoCard(
    spaceAccInfo: SpaceAccInfo,
    cover: String?,
    card: UserCardData?,
    isLoggedIn: Boolean = false,
    isFollowed: Boolean = false,
    isTogglingFollow: Boolean = false,
    followStatusLoading: Boolean = false,
    onToggleFollow: () -> Unit = {}
) {
    Column(Modifier.fillMaxWidth()) {
        if (!cover.isNullOrBlank()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                AsyncImage(fixPic(cover), null, Modifier.fillMaxWidth()
                    .height((maxWidth / 2.85f).coerceAtMost(172.dp)).clip(MaterialTheme.shapes.medium),
                    contentScale = ContentScale.Crop)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (spaceAccInfo.face.isNotBlank()) {
                AsyncImage(
                    model = fixPic(spaceAccInfo.face),
                    contentDescription = spaceAccInfo.name,
                    modifier = Modifier.size(68.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Person,
                        contentDescription = spaceAccInfo.name,
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                SelectionContainer {
                    Text(
                        text = spaceAccInfo.name,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (spaceAccInfo.sign.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    SelectionContainer {
                        Text(
                            text = spaceAccInfo.sign,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (isLoggedIn) {
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onToggleFollow,
                    colors = if (isFollowed) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
                    enabled = !isTogglingFollow && !followStatusLoading,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    if (followStatusLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = followButtonLabel(isFollowed),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
        if (card != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                Text("${formatCount(card.archive_count.toLong())}  视频", style = MaterialTheme.typography.titleSmall)
                VerticalDivider(Modifier.height(16.dp))
                Text("${formatCount(card.follower.toLong())}  粉丝", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
internal fun SeasonCard(season: SeasonSummary, onClick: () -> Unit) {
    val meta = season.meta
    ChannelRow(meta?.cover.orEmpty(), meta?.name ?: "合集", meta?.let { "${it.total} 个视频" }.orEmpty(),
        null, 0, onClick)
}

@Composable
internal fun SeasonVideoRow(item: SeasonArchiveItem, onClick: () -> Unit) {
    ChannelRow(item.pic, item.title, formatDuration(item.duration), item.stat?.view, item.pubdate, onClick)
}
