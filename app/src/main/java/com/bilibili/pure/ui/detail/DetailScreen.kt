package com.bilibili.pure.ui.detail

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.SnapSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.domain.model.FavFolder
import com.bilibili.pure.domain.model.QualityOption
import com.bilibili.pure.domain.model.SeasonArchiveItem
import com.bilibili.pure.domain.model.VideoPage
import com.bilibili.pure.ui.common.CreateFolderDialog
import com.bilibili.pure.ui.common.DismissSelectionCard
import com.bilibili.pure.ui.common.LocalSettings
import com.bilibili.pure.ui.common.fabAlignment
import com.bilibili.pure.ui.common.LocalViewModels
import com.bilibili.pure.ui.common.LocalWifi
import com.bilibili.pure.ui.player.PlayerScreen
import com.bilibili.pure.util.fixPic
import com.bilibili.pure.util.formatCount
import com.bilibili.pure.util.formatDuration
import com.bilibili.pure.util.formatPubdateCompact
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable

private fun fullResPic(url: String): String = fixPic(url).substringBefore("@")

private fun formatTimestamp(unixSeconds: Long): String {
    val now = System.currentTimeMillis() / 1000
    val diff = now - unixSeconds
    return when {
        diff < 60 -> "刚刚"
        diff < 3600 -> "${diff / 60}分钟前"
        diff < 86400 -> "${diff / 3600}小时前"
        diff < 604800 -> "${diff / 86400}天前"
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(unixSeconds * 1000))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    bvid: String,
    onBack: () -> Unit,
    mediaClient: okhttp3.Call.Factory,
    onUploaderClick: (mid: Long) -> Unit = {},
    onUserClick: (mid: Long) -> Unit = {},
    onCollectionVideoClick: (bvid: String) -> Unit = {},
    onOpenNote: (cvid: String) -> Unit = {},
    viewModel: DetailViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = LocalViewModels.current)
) {
    val uiState by viewModel.uiState.collectAsState()
    val settings = LocalSettings.current
    val wifi = LocalWifi.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showQualityDialog by remember { mutableStateOf(false) }
    var availableQualities by remember { mutableStateOf<List<QualityOption>>(emptyList()) }
    var isLoadingQualities by remember { mutableStateOf(false) }
    var pendingMobileDownload by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showUnfollowConfirm by remember { mutableStateOf(false) }

    fun startDownloadFlow() {
        if (isLoadingQualities) return
        val video = uiState.videoInfo ?: return
        isLoadingQualities = true
        scope.launch {
            try {
                viewModel.downloads.prepare(video).onSuccess { options ->
                    availableQualities = options
                    showQualityDialog = options.isNotEmpty()
                }.onFailure {
                    Toast.makeText(context, it.message ?: "获取画质信息失败", Toast.LENGTH_SHORT).show()
                }
            } finally {
                isLoadingQualities = false
            }
        }
    }

    fun submitDownload(quality: QualityOption, pages: List<VideoPage>? = null) {
        val video = uiState.videoInfo ?: return
        val submit = {
            val message = viewModel.downloads.submit(video, quality, pages)
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
        // 选择画质期间网络可能已切换，授权仅用于本次提交。
        if (settings.wifiOnlyDownload && !wifi.isConnected()) {
            pendingMobileDownload = submit
        } else submit()
    }

    LaunchedEffect(Unit) {
        if (uiState.videoInfo == null) {
            viewModel.load(bvid)
        }
    }

    var playing by remember(bvid) { mutableStateOf(false) }
    var startCid by remember(bvid) { mutableStateOf<Long?>(null) }
    var selectedTab by rememberSaveable(bvid) { mutableIntStateOf(0) }
    val commentsState = rememberLazyListState()
    val infoState = rememberLazyListState()
    val episodesState = rememberLazyListState()
    val video = uiState.videoInfo
    if (video == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (uiState.error == null) CircularProgressIndicator()
            else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(uiState.error.orEmpty(), Modifier.padding(16.dp))
                Button(onClick = { viewModel.load(bvid) }) { Text("重试") }
            }
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
            }
        }
    } else {
        val render: @Composable (VideoPage?, (VideoPage) -> Unit, @Composable () -> Unit) -> Unit =
            { current, selectPage, player ->
                WatchLayout(
                    video = video, state = uiState, current = current, selectPage = selectPage,
                    selectedTab = selectedTab, onTab = { selectedTab = it },
                    infoState = infoState, episodesState = episodesState,
                    onBack = onBack, onUploaderClick = onUploaderClick, onVideo = onCollectionVideoClick,
                    onFollow = {
                        when (followActionForClick(uiState.isFollowed)) {
                            FollowAction.Follow -> viewModel.toggleFollowUploader(video.owner.mid)
                            FollowAction.ConfirmUnfollow -> showUnfollowConfirm = true
                        }
                    },
                    onFavorite = { viewModel.onFavoriteClick(video.aid) },
                    onDownload = ::startDownloadFlow, preparing = isLoadingQualities,
                    player = player,
                    comments = {
                        CommentsPane(uiState, commentsState, viewModel, onUserClick, onOpenNote)
                    }
                )
            }
        if (playing) {
            PlayerScreen(
                bvid = bvid, onBack = onBack, mediaClient = mediaClient, startCid = startCid, detail = video,
                onEntryCancelled = { playing = false }, inlineLayout = render
            )
        } else {
            render(null, { page ->
                startCid = page.cid
                playing = true
            }) {
                VideoPoster(video, onBack) {
                    startCid = null
                    playing = true
                }
            }
        }
    }

    if (showQualityDialog && video != null) {
        DownloadSheet(
            pages = video.pages.orEmpty(),
            qualities = availableQualities,
            onConfirm = { quality, pages ->
                showQualityDialog = false
                submitDownload(quality, pages)
            },
            onDismiss = { showQualityDialog = false }
        )
    }

    pendingMobileDownload?.let { submit ->
        AlertDialog(
            onDismissRequest = { pendingMobileDownload = null },
            title = { Text("移动网络下载") },
            text = { Text("当前为移动网络，下载将消耗流量，是否继续？") },
            confirmButton = {
                TextButton(onClick = {
                    pendingMobileDownload = null
                    submit()
                }) {
                    Text("继续")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingMobileDownload = null }) {
                    Text("取消")
                }
            }
        )
    }

    if (showUnfollowConfirm) {
        val ownerName = uiState.videoInfo?.owner?.name ?: ""
        AlertDialog(
            onDismissRequest = { showUnfollowConfirm = false },
            title = { Text("取消关注") },
            text = { Text("确定取消关注「$ownerName」？") },
            confirmButton = {
                TextButton(onClick = {
                    showUnfollowConfirm = false
                    uiState.videoInfo?.owner?.mid?.let { viewModel.toggleFollowUploader(it) }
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

    val favError = uiState.favError
    LaunchedEffect(favError) {
        if (favError != null) {
            Toast.makeText(context, favError, Toast.LENGTH_SHORT).show()
            viewModel.clearFavError()
        }
    }

    if (uiState.favPickerVisible && uiState.videoInfo != null) {
        val aid = uiState.videoInfo!!.aid
        FavFolderSelectionDialog(
            folders = uiState.favFolders,
            loading = uiState.favPickerLoading,
            selectedFolderId = uiState.selectedFolderId,
            busy = uiState.isTogglingFavorite,
            covers = uiState.folderCovers,
            onSelect = { viewModel.selectFavFolder(it) },
            onConfirm = { viewModel.confirmFavorite(aid) },
            onCreateFolder = { viewModel.openCreateFolder() },
            onDismiss = { viewModel.dismissFavPicker() }
        )
    }

    if (uiState.showCreateFolder && uiState.videoInfo != null) {
        val aid = uiState.videoInfo!!.aid
        CreateFolderDialog(
            creating = uiState.creatingFolder,
            onConfirm = { title, intro, privacy ->
                viewModel.createFavFolder(aid, title, intro, privacy)
            },
            onDismiss = { viewModel.dismissCreateFolder() }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DownloadSheet(
    pages: List<VideoPage>,
    qualities: List<QualityOption>,
    onConfirm: (QualityOption, List<VideoPage>?) -> Unit,
    onDismiss: () -> Unit
) {
    var quality by remember(qualities) { mutableStateOf(qualities.first()) }
    var selection by remember(pages) { mutableStateOf(emptySet<Int>()) }
    val multiple = pages.size > 1
    val allSelected = selection.size == pages.size
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface, dragHandle = null
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("下载视频", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "关闭") }
            }
            HorizontalDivider()
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    Text("清晰度", Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        qualities.forEach { option ->
                            FilterChip(
                                selected = option == quality,
                                onClick = { quality = option },
                                label = { Text(option.description) },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                border = null
                            )
                        }
                    }
                }
                if (multiple) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("选择分集", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { selection = if (allSelected) emptySet() else pages.map { it.page }.toSet() }) {
                                Text(if (allSelected) "取消全选" else "全选")
                            }
                        }
                    }
                    items(pages, key = { it.cid }) { page ->
                        val selected = page.page in selection
                        Row(Modifier.fillMaxWidth().toggleable(selected) {
                            selection = if (it) selection + page.page else selection - page.page
                        }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(selected, onCheckedChange = null)
                            Text("${page.page}  ${page.part}", Modifier.weight(1f).padding(horizontal = 12.dp),
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(formatDuration(page.duration), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider()
                    }
                }
            }
            Button(
                onClick = { onConfirm(quality, if (multiple) pages.filter { it.page in selection } else null) },
                enabled = !multiple || selection.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text(if (!multiple) "确认下载" else "下载 ${selection.size} 集") }
        }
    }
}

@Composable
private fun FavFolderSelectionDialog(
    folders: List<FavFolder>,
    loading: Boolean,
    selectedFolderId: Long?,
    busy: Boolean,
    covers: Map<Long, String>,
    onSelect: (Long) -> Unit,
    onConfirm: () -> Unit,
    onCreateFolder: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("选择收藏夹") },
        text = {
            when {
                loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("加载中…")
                }
                folders.isEmpty() -> Text("还没有收藏夹，点击下方新建")
                else -> LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(folders, key = { it.id }) { folder ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy) { onSelect(folder.id) }
                        ) {
                            RadioButton(
                                selected = folder.id == selectedFolderId,
                                onClick = { if (!busy) onSelect(folder.id) },
                                enabled = !busy
                            )
                            val cover = covers[folder.id]
                            if (!cover.isNullOrEmpty()) {
                                AsyncImage(
                                    model = cover,
                                    contentDescription = folder.title,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${folder.mediaCount}个视频",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !busy && !loading && selectedFolderId != null
            ) {
                Text("收藏")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onCreateFolder, enabled = !busy && !loading) {
                    Text("新建收藏夹")
                }
                TextButton(onClick = onDismiss, enabled = !busy) {
                    Text("取消")
                }
            }
        }
    )
}

@Composable
private fun CommentsPane(
    state: DetailUiState,
    listState: LazyListState,
    viewModel: DetailViewModel,
    onUserClick: (Long) -> Unit,
    onOpenNote: (String) -> Unit
) {
    val videoInfo = state.videoInfo ?: return
    val comments = state.comments
    val pinnedComments = state.pinnedComments
    val expandedReplies = state.expandedReplies
    val replyThreads = state.replyThreads
    val loadingMore = state.commentPage.loading
    val commentPageFailed = state.commentPage.retryRequired
    val hasMoreComments = state.commentPage.hasMore
    val isLoggedIn = state.isLoggedIn
    val togglingLikes = state.togglingLikes
    fun onToggleCommentLike(rpid: Long) = viewModel.toggleCommentLike(videoInfo.aid, rpid)
    fun onToggleReplies(rpid: Long) = viewModel.toggleReplies(videoInfo.aid, rpid)
    fun onLoadMoreComments(manual: Boolean) = viewModel.loadMoreComments(videoInfo.aid, manual)
    val context = LocalContext.current

    val nearBottom by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 5
        }
    }

    LaunchedEffect(commentPageFailed, nearBottom, hasMoreComments, loadingMore, comments) {
        if (!commentPageFailed && nearBottom && hasMoreComments && !loadingMore && comments != null) {
            delay(500)
            onLoadMoreComments(false)
        }
    }

    val scope = rememberCoroutineScope()
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex >= 6 }
    }

    fun toggleRepliesWithAnchor(rpid: Long) {
        if (rpid !in expandedReplies) {
            onToggleReplies(rpid)
            return
        }
        val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
        val target = collapseScrollTargetIndex(
            rpid = rpid,
            isPinned = pinnedComments.any { it.rpid == rpid },
            threadChildRpids = replyThreads[rpid]?.items?.map { it.rpid } ?: emptyList(),
            firstVisibleKey = first?.key,
            firstVisibleIndex = first?.index ?: 0
        )
        if (target == null) {
            onToggleReplies(rpid)
        } else {
            scope.launch {
                listState.scrollToItem(target)
                onToggleReplies(rpid)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item(key = "comments_header") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3 to "热门", 2 to "最新").forEach { (mode, name) ->
                        val active = state.commentSortMode == mode
                        TextButton(
                            onClick = { viewModel.setCommentSort(videoInfo.aid, mode) },
                            colors = ButtonDefaults.textButtonColors(
                                containerColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text(name) }
                    }
                }
            }
            if (state.loadingComments) {
                item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            } else if (pinnedComments.isEmpty() && comments.isNullOrEmpty()) {
                item {
                    if (comments == null) {
                        TextButton(onClick = { viewModel.setCommentSort(videoInfo.aid, state.commentSortMode) }) {
                            Text("加载失败，点击重试")
                        }
                    } else Text("暂无评论", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (pinnedComments.isNotEmpty()) {
                pinnedComments.forEach { comment ->
                    val rpid = comment.rpid
                    val thread = replyThreads[rpid]
                    val isExpanded = rpid in expandedReplies
                    item(key = "pinned_$rpid") {
                        CommentCard(
                            comment = comment,
                            thread = thread,
                            isExpanded = isExpanded,
                            isPinned = true,
                            isLiked = comment.action == 1,
                            isTogglingLike = comment.rpid in togglingLikes,
                            onToggle = { toggleRepliesWithAnchor(rpid) },
                            onUserClick = onUserClick,
                            onOpenNote = onOpenNote,
                            onToggleLike = {
                                if (isLoggedIn) onToggleCommentLike(comment.rpid)
                                else Toast.makeText(context, "请先登录", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                    if (isExpanded && thread != null) {
                        thread.items.forEach { reply ->
                            item(key = "pinned_r_$rpid:${reply.rpid}") {
                                ReplyRow(
                                    reply = reply,
                                    onUserClick = onUserClick,
                                    onOpenNote = onOpenNote,
                                    isLiked = reply.action == 1,
                                    isTogglingLike = reply.rpid in togglingLikes,
                                    onToggleLike = {
                                        if (isLoggedIn) onToggleCommentLike(reply.rpid)
                                        else Toast.makeText(context, "请先登录", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                        item(key = "pinned_collapse_$rpid") {
                            TextButton(
                                onClick = { toggleRepliesWithAnchor(rpid) },
                                modifier = Modifier.padding(start = 32.dp)
                            ) {
                                Text("收起回复")
                            }
                        }
                    }
                }
            }

            if (comments != null) {
                comments.forEach { comment ->
                    val rpid = comment.rpid
                    val thread = replyThreads[rpid]
                    val isExpanded = rpid in expandedReplies

                    item(key = rpid) {
                        CommentCard(
                            comment = comment,
                            thread = thread,
                            isExpanded = isExpanded,
                            isPinned = false,
                            isLiked = comment.action == 1,
                            isTogglingLike = comment.rpid in togglingLikes,
                            onToggle = { toggleRepliesWithAnchor(rpid) },
                            onUserClick = onUserClick,
                            onOpenNote = onOpenNote,
                            onToggleLike = {
                                if (isLoggedIn) onToggleCommentLike(comment.rpid)
                                else Toast.makeText(context, "请先登录", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }

                    if (isExpanded && thread != null) {
                        thread.items.forEach { reply ->
                            item(key = "r_$rpid:${reply.rpid}") {
                                ReplyRow(
                                    reply = reply,
                                    onUserClick = onUserClick,
                                    onOpenNote = onOpenNote,
                                    isLiked = reply.action == 1,
                                    isTogglingLike = reply.rpid in togglingLikes,
                                    onToggleLike = {
                                        if (isLoggedIn) onToggleCommentLike(reply.rpid)
                                        else Toast.makeText(context, "请先登录", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                        item(key = "collapse_$rpid") {
                            TextButton(
                                onClick = { toggleRepliesWithAnchor(rpid) },
                                modifier = Modifier.padding(start = 32.dp)
                            ) {
                                Text("收起回复")
                            }
                        }
                    }
                }
            }

            item(key = "bottom") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when {
                        loadingMore -> CircularProgressIndicator(Modifier.size(24.dp))
                        hasMoreComments -> TextButton(onClick = { onLoadMoreComments(true) }) {
                            Text(if (commentPageFailed) "加载失败，点击重试" else "加载更多评论", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        if (showScrollToTop) {
            SmallFloatingActionButton(
                onClick = { scope.launch { listState.scrollToItem(0) } },
                modifier = Modifier.align(fabAlignment(LocalSettings.current.leftHandedFab)).padding(16.dp)
            ) { Icon(Icons.Default.KeyboardArrowUp, "回到顶部") }
        }
    }
}

@Composable
private fun CommentCard(
    comment: com.bilibili.pure.domain.model.CommentItem,
    thread: ReplyThread?,
    isExpanded: Boolean,
    isPinned: Boolean = false,
    isLiked: Boolean = false,
    isTogglingLike: Boolean = false,
    onToggle: () -> Unit,
    onUserClick: (mid: Long) -> Unit = {},
    onOpenNote: (cvid: String) -> Unit = {},
    onToggleLike: () -> Unit = {}
) {
    val isNote = comment.isNoteComment()
    val noteCvid = if (isNote) comment.getNoteCvid() else null
    DismissSelectionCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = if (comment.rcount > 0) ({ onToggle() }) else null,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row {
                AsyncImage(
                    model = fixPic(comment.member.avatar),
                    contentDescription = comment.member.uname,
                    modifier = Modifier.size(38.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = comment.member.uname,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clickable { onUserClick(comment.member.mid) }
                        )
                        if (isPinned) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ) {
                                Text(
                                    text = "置顶",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (isNote) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ) {
                                Text(
                                    text = "笔记",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatTimestamp(comment.ctime),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    SelectionContainer {
                        CommentText(
                            message = comment.getNotePreview(),
                            emote = comment.content.emote,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    comment.content.pictures?.let { pictures ->
                        CommentPicturesRow(pictures = pictures)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (comment.rcount > 0) {
                            Text(
                                text = when {
                                    thread?.isLoading == true -> "加载中..."
                                    thread?.hasMore == false && isExpanded -> "${comment.rcount} 条回复"
                                    isExpanded -> "收起回复"
                                    else -> "${comment.rcount} 条回复"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isNote && noteCvid != null) {
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "📒 查看笔记 >",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { onOpenNote(noteCvid) }
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        CommentLikeButton(
                            liked = isLiked,
                            likeCount = comment.like,
                            enabled = !isTogglingLike,
                            onClick = onToggleLike
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplyRow(
    reply: com.bilibili.pure.domain.model.CommentItem,
    onUserClick: (mid: Long) -> Unit = {},
    onOpenNote: (cvid: String) -> Unit = {},
    isLiked: Boolean = false,
    isTogglingLike: Boolean = false,
    onToggleLike: () -> Unit = {}
) {
    val isNote = reply.isNoteComment()
    val noteCvid = if (isNote) reply.getNoteCvid() else null
    Row(modifier = Modifier.padding(start = 32.dp)) {
        AsyncImage(
            model = fixPic(reply.member.avatar),
            contentDescription = reply.member.uname,
            modifier = Modifier.size(24.dp),
            contentScale = ContentScale.Crop
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = reply.member.uname,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clickable { onUserClick(reply.member.mid) }
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = formatTimestamp(reply.ctime),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SelectionContainer {
                CommentText(
                    message = reply.getNotePreview(),
                    emote = reply.content.emote,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            reply.content.pictures?.let { pictures ->
                CommentPicturesRow(pictures = pictures)
            }
            if (isNote && noteCvid != null) {
                Text(
                    text = "📒 查看笔记 >",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenNote(noteCvid) }
                        .padding(top = 2.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                CommentLikeButton(
                    liked = isLiked,
                    likeCount = reply.like,
                    compact = true,
                    enabled = !isTogglingLike,
                    onClick = onToggleLike
                )
            }
        }
    }
}

@Composable
private fun CommentLikeButton(
    liked: Boolean,
    likeCount: Int,
    enabled: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
    ) {
        Icon(
            imageVector = if (liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
            contentDescription = if (liked) "取消点赞" else "点赞",
            modifier = Modifier.size(if (compact) 14.dp else 16.dp),
            tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = formatCount(likeCount.toLong()),
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            color = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CommentPicturesRow(pictures: List<com.bilibili.pure.domain.model.CommentPicture>) {
    var showViewer by remember { mutableStateOf(false) }
    var initialIndex by remember { mutableStateOf(0) }

    Row(
        modifier = Modifier
            .padding(top = 4.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        pictures.forEachIndexed { index, picture ->
            val ratio = if (picture.imgWidth > 0 && picture.imgHeight > 0)
                picture.imgWidth.toFloat() / picture.imgHeight.toFloat() else 1f
            AsyncImage(
                model = fixPic(picture.imgSrc),
                contentDescription = null,
                modifier = Modifier
                    .height(80.dp)
                    .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(4.dp))
                    .clickable {
                        initialIndex = index
                        showViewer = true
                    },
                contentScale = ContentScale.Crop
            )
        }
    }

    if (showViewer) {
        CommentImageViewer(
            pictures = pictures,
            initialIndex = initialIndex,
            onClose = { showViewer = false }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommentImageViewer(
    pictures: List<com.bilibili.pure.domain.model.CommentPicture>,
    initialIndex: Int,
    onClose: () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val context = LocalContext.current
        val images = com.bilibili.pure.ui.common.LocalCommentImages.current
        val scope = rememberCoroutineScope()
        var showActions by remember { mutableStateOf(false) }
        var currentScale by remember { mutableStateOf(1f) }
        val pagerState = rememberPagerState(
            initialPage = initialIndex,
            pageCount = { pictures.size }
        )

        val savePermissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                scope.launch {
                    images.saveToGallery(context, fullResPic(pictures[pagerState.currentPage].imgSrc))
                }
            } else {
                Toast.makeText(context, "需要存储权限才能保存图片", Toast.LENGTH_SHORT).show()
            }
        }

        LaunchedEffect(pagerState.currentPage) {
            currentScale = 1f
        }

        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f))) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = currentScale <= 1.01f,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                ZoomableImage(
                    model = fullResPic(pictures[page].imgSrc),
                    contentDescription = null,
                    onTap = {
                        if (showActions) showActions = false else onClose()
                    },
                    onLongPress = { showActions = true },
                    onScaleChanged = { currentScale = it }
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (showActions) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        ViewerActionButton(
                            icon = Icons.Outlined.FileDownload,
                            label = "保存",
                            onClick = {
                                showActions = false
                                val url = fullResPic(pictures[pagerState.currentPage].imgSrc)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    scope.launch {
                                        images.saveToGallery(context, url)
                                    }
                                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
                                    scope.launch {
                                        images.saveToGallery(context, url)
                                    }
                                } else {
                                    savePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                }
                            }
                        )
                        ViewerActionButton(
                            icon = Icons.Outlined.ContentCopy,
                            label = "复制",
                            onClick = {
                                showActions = false
                                scope.launch {
                                    images.copyToClipboard(context, fullResPic(pictures[pagerState.currentPage].imgSrc))
                                }
                            }
                        )
                    }
                }
                Text(
                    text = "${pagerState.currentPage + 1} / ${pictures.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun ZoomableImage(
    model: Any?,
    contentDescription: String?,
    onTap: () -> Unit,
    onLongPress: () -> Unit = {},
    onScaleChanged: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val request = remember(model) {
        ImageRequest.Builder(context)
            .data(model)
            .size(4096)
            .build()
    }
    // telephoto:捏合缩放/双击切换/拖动/单击/长按全部内置,并自动把未缩放时的
    // 横滑让位给外层 HorizontalPager 翻页、放大后拖动归自己
    val zoomState = rememberZoomableState(
        zoomSpec = ZoomSpec(maxZoomFactor = 3f)
    )

    LaunchedEffect(model) {
        zoomState.resetZoom(SnapSpec())
    }

    // zoomFraction:0=完全缩小(未放大),>0=已放大。用于驱动外层 Pager 的翻页开关
    LaunchedEffect(zoomState) {
        snapshotFlow { zoomState.zoomFraction }
            .collect { fraction -> onScaleChanged(fraction ?: 0f) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zoomable(
                state = zoomState,
                onClick = { onTap() },
                onLongClick = { onLongPress() },
            ),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun ViewerActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = Color.Black.copy(alpha = 0.4f),
        contentColor = Color.White
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CollectionBottomSheet(
    seasonTitle: String,
    episodes: List<SeasonArchiveItem>,
    currentBvid: String,
    onDismiss: () -> Unit,
    onEpisodeClick: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.6f)
        ) {
            var sortDesc by remember { mutableStateOf(true) }
            val sortedEpisodes = remember(episodes, sortDesc) {
                if (sortDesc) episodes.sortedByDescending { it.pubdate }
                else episodes.sortedBy { it.pubdate }
            }

            // Title bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "合集：$seasonTitle（${episodes.size}集）",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(onClick = { sortDesc = !sortDesc }) {
                    Icon(
                        if (sortDesc) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (sortDesc) "最新" else "最旧")
                }
            }

            HorizontalDivider()

            // Episode list
            if (sortedEpisodes.isEmpty()) {
                Text(
                    text = "（暂无分集）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                val listState = rememberLazyListState()
                var isFirstSort by remember { mutableStateOf(true) }

                // Scroll to current video (one-shot on first open)
                LaunchedEffect(Unit) {
                    val index = sortedEpisodes.indexOfFirst { it.bvid == currentBvid }
                    Log.d(BilibiliApp.TAG, "scroll to current: bvid=$currentBvid size=${sortedEpisodes.size} index=$index")
                    if (index > 0) {
                        listState.scrollToItem(index)
                        Log.d(BilibiliApp.TAG, "scrolled to index $index")
                    }
                }

                // Scroll to top on sort toggle (skip first)
                LaunchedEffect(sortDesc) {
                    if (isFirstSort) {
                        isFirstSort = false
                    } else {
                        listState.scrollToItem(0)
                    }
                }

                LazyColumn(state = listState) {
                    items(
                        count = sortedEpisodes.size,
                        key = { sortedEpisodes[it].bvid }
                    ) { index ->
                        val item = sortedEpisodes[index]
                        BottomSheetEpisodeRow(
                            item = item,
                            isCurrent = item.bvid == currentBvid,
                            onClick = { onEpisodeClick(item.bvid) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomSheetEpisodeRow(
    item: SeasonArchiveItem,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isCurrent) { onClick() }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Cover image with duration badge
        val coverUrl = item.pic.let { pic ->
            when {
                pic.startsWith("//") -> "https:$pic"
                pic.startsWith("http://") -> "https:${pic.removePrefix("http:")}"
                else -> pic
            }
        }
        if (coverUrl.isNotBlank()) {
            Box {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = item.title,
                    modifier = Modifier
                        .size(width = 120.dp, height = 68.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    contentScale = ContentScale.Crop
                )
                val duration = item.duration
                if (duration > 0) {
                    Text(
                        text = formatDuration(duration),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(topStart = 4.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        } else {
            if (isCurrent) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = "当前播放",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Spacer(modifier = Modifier.size(20.dp))
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title.ifBlank { item.bvid },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${formatCount(item.stat?.view ?: 0)}播放",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.pubdate > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatPubdateCompact(item.pubdate),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
