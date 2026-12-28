package com.bilibili.pure.ui.detail

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.bilibili.pure.domain.model.SeasonArchiveItem
import com.bilibili.pure.domain.model.VideoInfo
import com.bilibili.pure.domain.model.VideoPage
import com.bilibili.pure.ui.common.Brand
import com.bilibili.pure.ui.common.swipeTabs
import com.bilibili.pure.ui.common.Cover
import com.bilibili.pure.ui.common.DismissSelectionClickable
import com.bilibili.pure.util.fixPic
import com.bilibili.pure.util.formatCount
import com.bilibili.pure.util.formatDuration
import com.bilibili.pure.util.formatPubdate
import kotlinx.coroutines.launch

private val LocalWideWatch = staticCompositionLocalOf { false }

@Composable
internal fun VideoPoster(video: VideoInfo, onBack: () -> Unit, onPlay: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClickLabel = "播放", onClick = onPlay)) {
        AsyncImage(fixPic(video.pic), video.title, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = .4f), Color.Transparent, Color.Black.copy(alpha = .65f))
        )))
        if (!LocalWideWatch.current) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Color.White) }
        Row(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PlayArrow, null, Modifier.size(32.dp), tint = Color.White)
            Text("播放", color = Color.White, style = MaterialTheme.typography.titleSmall)
            video.pages?.singleOrNull()?.duration?.takeIf { it > 0 }?.let {
                Text("   " + formatDuration(it), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private data class Episode(
    val number: Int, val title: String, val pic: String, val duration: Long,
    val page: VideoPage? = null, val bvid: String? = null
)

@Composable
internal fun WatchLayout(
    video: VideoInfo, state: DetailUiState, current: VideoPage?, selectPage: (VideoPage) -> Unit,
    selectedTab: Int, onTab: (Int) -> Unit, infoState: LazyListState, episodesState: LazyListState,
    onBack: () -> Unit, onUploaderClick: (Long) -> Unit, onVideo: (String) -> Unit,
    onFollow: () -> Unit, onFavorite: () -> Unit, onDownload: () -> Unit, preparing: Boolean,
    player: @Composable () -> Unit, comments: @Composable () -> Unit
) {
    val season = state.ugcSeason
    val collection = remember(season) {
        season?.sections.orEmpty().flatMap { it.episodes.orEmpty() }.filter { it.bvid.isNotBlank() }
            .distinctBy { it.bvid }.map { ep ->
                SeasonArchiveItem(
                    bvid = ep.bvid, title = ep.arc?.title ?: ep.title, pic = ep.arc?.pic.orEmpty(),
                    duration = ep.arc?.duration ?: ep.page?.duration ?: 0,
                    pubdate = ep.arc?.pubdate ?: 0, stat = ep.arc?.stat
                )
            }
    }
    val parts = video.pages.orEmpty()
    val multiPart = parts.size > 1
    var reversed by rememberSaveable { mutableStateOf(false) }
    var showCollection by remember { mutableStateOf(false) }
    val episodes = remember(parts, collection, reversed) {
        val entries = if (multiPart) {
            parts.map { Episode(it.page, it.part, video.pic, it.duration, page = it) }
        } else collection.mapIndexed { n, it ->
            Episode(n + 1, it.title, it.pic, it.duration, bvid = it.bvid)
        }
        if (reversed) entries.asReversed() else entries
    }
    val hasEpisodes = episodes.size > 1
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val heading = if (multiPart) "选集" else season?.title.orEmpty().ifBlank { "合集" }

    if (showCollection) {
        CollectionBottomSheet(season?.title.orEmpty(), collection, video.bvid, { showCollection = false }) {
            showCollection = false
            if (it != video.bvid) onVideo(it)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 720.dp || (maxWidth >= 560.dp && maxWidth > maxHeight)
        val commentsOnly = wide && !hasEpisodes
        val showComments = selectedTab == 1 || commentsOnly
        val showEpisodes = !showComments && hasEpisodes && (wide || selectedTab == 2)
        val maxVideoHeight = maxHeight * if (wide) .65f else .50f
        val info: @Composable () -> Unit = {
            LazyColumn(state = infoState, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                item {
                    VideoSummary(video, state, onUploaderClick, onFollow, onFavorite, onDownload, preparing)
                }
                if (multiPart && collection.isNotEmpty()) {
                    item {
                        TextButton(onClick = { showCollection = true }) { Text("合集 · ${season?.title.orEmpty()}") }
                    }
                }
                if (!wide && hasEpisodes) {
                    item {
                        Row(Modifier.fillMaxWidth().clickable { onTab(2) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(heading, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Text("共 ${episodes.size} 集", style = MaterialTheme.typography.bodyMedium)
                            Icon(Icons.Outlined.ChevronRight, "全部选集")
                        }
                    }
                    items(episodes.take(3)) { episode ->
                        EpisodeRow(episode, video.bvid, current, selectPage, onVideo)
                    }
                }
            }
        }
        val panel: @Composable () -> Unit = {
            val swipe = if (!wide && selectedTab in 0..1) {
                Modifier.swipeTabs(selectedTab) { step ->
                    val target = selectedTab + step
                    if (target in 0..1) onTab(target)
                }
            } else Modifier
            Column(Modifier.fillMaxSize().then(swipe)) {
                if (!wide && showEpisodes) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(heading, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("共 ${episodes.size} 集", style = MaterialTheme.typography.bodySmall)
                        IconButton(onClick = { onTab(0) }) { Icon(Icons.Outlined.Close, "关闭选集") }
                    }
                } else {
                    TabRow(
                        selectedTabIndex = if (showComments && !commentsOnly) 1 else 0,
                        containerColor = colors.surface, contentColor = colors.primary
                    ) {
                        if (!commentsOnly) {
                            Tab(selected = !showComments, onClick = { onTab(0) },
                                unselectedContentColor = colors.onSurfaceVariant,
                                text = { Text(if (wide) "选集  ${episodes.size}" else "简介") })
                        }
                        Tab(selected = showComments, onClick = { if (!commentsOnly) onTab(1) },
                            unselectedContentColor = colors.onSurfaceVariant,
                            text = { Text("评论  " + formatCount(video.stat.reply)) })
                    }
                }
                when {
                    showComments -> comments()
                    showEpisodes -> {
                        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (multiPart) video.title else heading, Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = {
                                reversed = !reversed
                                scope.launch { episodesState.scrollToItem(0) }
                            }) { Icon(Icons.Outlined.SwapVert, "切换排序") }
                        }
                        LazyColumn(state = episodesState, contentPadding = PaddingValues(horizontal = 10.dp)) {
                            items(episodes, key = { it.number }) { episode ->
                                EpisodeRow(episode, video.bvid, current, selectPage, onVideo)
                            }
                        }
                    }
                    else -> info()
                }
            }
        }
        if (wide) {
            Column {
                Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                        Text(" 返回")
                    }
                    Spacer(Modifier.width(14.dp))
                    Brand(compact = true)
                }
                HorizontalDivider()
                Row(Modifier.fillMaxSize().padding(top = 10.dp, end = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.padding(horizontal = 14.dp).heightIn(max = maxVideoHeight)
                            .fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(12.dp))) {
                            CompositionLocalProvider(LocalWideWatch provides true) { player() }
                        }
                        info()
                    }
                    Box(Modifier.fillMaxHeight().width(1.dp).background(colors.outlineVariant))
                    Box(Modifier.fillMaxWidth(.34f).widthIn(min = 270.dp)) { panel() }
                }
            }
        } else {
            Column {
                Box(Modifier.heightIn(max = maxVideoHeight).fillMaxWidth().aspectRatio(16f / 9)) { player() }
                panel()
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode, bvid: String, current: VideoPage?,
    selectPage: (VideoPage) -> Unit, onVideo: (String) -> Unit
) {
    val selected = if (episode.page != null) episode.page.cid == current?.cid else episode.bvid == bvid
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
        .background(if (selected) colors.primaryContainer else Color.Transparent)
        .clickable(enabled = !selected) {
            if (episode.page != null) selectPage(episode.page) else episode.bvid?.let(onVideo)
        }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(episode.pic, if (episode.duration > 0) formatDuration(episode.duration) else "", Modifier.width(96.dp))
        Text(episode.number.toString().padStart(2, '0') + "  " + episode.title,
            Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = if (selected) colors.primary else colors.onSurface, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun VideoSummary(
    video: VideoInfo, state: DetailUiState, onUploaderClick: (Long) -> Unit,
    onFollow: () -> Unit, onFavorite: () -> Unit, onDownload: () -> Unit, preparing: Boolean
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable { mutableStateOf(false) }
    var truncated by remember { mutableStateOf(false) }
    SelectionContainer { Text(video.title, style = MaterialTheme.typography.headlineSmall) }
    val stats = listOf("${formatCount(video.stat.view)} 次播放", "${formatCount(video.stat.like)} 赞",
        "${formatCount(video.stat.danmaku)} 弹幕", formatPubdate(video.pubdate))
    Text(stats.filter { it.isNotEmpty() }.joinToString("  ·  "), Modifier.padding(vertical = 6.dp),
        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        DismissSelectionClickable(Modifier.weight(1f), { onUploaderClick(video.owner.mid) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(fixPic(video.owner.face), null, Modifier.size(40.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop)
                Spacer(Modifier.width(10.dp))
                SelectionContainer { Text(video.owner.name, style = MaterialTheme.typography.titleMedium) }
            }
        }
        if (state.isLoggedIn) {
            Button(onFollow, enabled = !state.isTogglingFollow && !state.followStatusLoading,
                shape = RoundedCornerShape(10.dp)) { Text(followButtonLabel(state.isFollowed)) }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        SummaryAction(if (state.isFavorited) Icons.Filled.Star else Icons.Outlined.StarBorder,
            (if (state.isFavorited) "已收藏 " else "收藏 ") + formatCount(state.favoriteCount),
            favoriteButtonEnabled(state.isTogglingFavorite, state.favStatusLoading), onFavorite)
        SummaryAction(Icons.Outlined.FileDownload, if (preparing) "获取画质中" else "下载", !preparing, onDownload)
        SummaryAction(Icons.Outlined.Share, "分享") {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "【${video.title}】https://www.bilibili.com/video/${video.bvid}")
            }
            try {
                context.startActivity(Intent.createChooser(intent, "分享到"))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, "未找到可分享的应用", Toast.LENGTH_SHORT).show()
            }
        }
    }
    HorizontalDivider(Modifier.padding(vertical = 10.dp))
    if (video.desc.isNotBlank()) {
        SelectionContainer {
            Text(video.desc, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) truncated = it.hasVisualOverflow })
        }
        if (truncated || expanded) {
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起" else "展开全部") }
        }
    }
}

@Composable
private fun SummaryAction(icon: ImageVector, title: String, enabled: Boolean = true, click: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled, onClick = click)
        .padding(vertical = 8.dp, horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null)
        Spacer(Modifier.height(3.dp))
        Text(title, style = MaterialTheme.typography.labelMedium)
    }
}
