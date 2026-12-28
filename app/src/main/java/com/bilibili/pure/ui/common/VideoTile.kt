package com.bilibili.pure.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.bilibili.pure.domain.model.SearchVideoItem
import com.bilibili.pure.domain.player.RecentVideo
import com.bilibili.pure.util.*

@Composable
fun Cover(url: String, badge: String, modifier: Modifier = Modifier, fraction: Float = 0f) {
    Box(modifier.aspectRatio(16f / 9).clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        AsyncImage(fixPic(url), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        if (badge.isNotEmpty()) Text(badge, Modifier.align(Alignment.BottomEnd).padding(6.dp)
            .background(Color.Black.copy(alpha = .69f), RoundedCornerShape(5.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp), color = Color.White, style = MaterialTheme.typography.labelSmall)
        if (fraction > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(fraction.coerceAtMost(1f))
            .height(3.dp).background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
fun VideoTile(video: SearchVideoItem, progress: Float, showDate: Boolean, onClick: () -> Unit) {
    DismissSelectionClickable(Modifier.fillMaxWidth(), onClick) {
        Column {
            Cover(video.pic, video.duration, Modifier.fillMaxWidth(), progress)
            Spacer(Modifier.height(8.dp))
            SelectionContainer {
                Text(video.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = if (showDate) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(5.dp))
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!video.authorAvatar.isNullOrBlank()) {
                        AsyncImage(fixPic(video.authorAvatar.orEmpty()), null, Modifier.size(20.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop)
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(video.author, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(7.dp))
                    Icon(Icons.Outlined.PlayArrow, null, Modifier.size(15.dp))
                    Text(formatCount(video.playCount), style = MaterialTheme.typography.bodySmall)
                    if (showDate && video.pubdate > 0) Text(" · " + formatPubdateCompact(video.pubdate),
                        style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun RecentRow(item: RecentVideo, click: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { click(item.bvid) }.padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Cover(item.cover, formatDuration(item.duration), Modifier.widthIn(max = 460.dp).fillMaxWidth(.43f),
            item.progress.toFloat() / item.duration.coerceAtLeast(1))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(5.dp))
            Text(item.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(if (item.progress >= item.duration * .95) "已看完" else "看到 " + formatDuration(item.progress),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}
