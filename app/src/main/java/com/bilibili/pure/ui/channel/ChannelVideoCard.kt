package com.bilibili.pure.ui.channel

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bilibili.pure.domain.model.UserVideoItem
import com.bilibili.pure.ui.common.Cover
import com.bilibili.pure.ui.common.DismissSelectionClickable
import com.bilibili.pure.util.formatCount
import com.bilibili.pure.util.formatPubdateCompact

@Composable
internal fun ChannelVideoCard(video: UserVideoItem, onClick: () -> Unit) {
    ChannelRow(video.pic, video.title, video.duration, video.playCount, video.pubdate, onClick)
}

@Composable
internal fun ChannelRow(
    cover: String, title: String, badge: String, plays: Long?, published: Long, onClick: () -> Unit
) {
    DismissSelectionClickable(Modifier.fillMaxWidth(), onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Cover(cover, badge, Modifier.fillMaxWidth(.42f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SelectionContainer {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val color = MaterialTheme.colorScheme.onSurfaceVariant
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (plays != null) {
                        Icon(Icons.Outlined.PlayArrow, "播放量", Modifier.size(16.dp), tint = color)
                        Text(formatCount(plays), style = MaterialTheme.typography.bodySmall, color = color)
                    }
                    if (published > 0) Text((if (plays == null) "" else " · ") + formatPubdateCompact(published),
                        style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
