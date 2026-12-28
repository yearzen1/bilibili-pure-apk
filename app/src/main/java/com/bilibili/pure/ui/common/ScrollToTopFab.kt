package com.bilibili.pure.ui.common

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

internal fun fabAlignment(leftHanded: Boolean, centered: Boolean = false): Alignment = when {
    centered && leftHanded -> AbsoluteAlignment.CenterLeft
    centered -> AbsoluteAlignment.CenterRight
    leftHanded -> AbsoluteAlignment.BottomLeft
    else -> AbsoluteAlignment.BottomRight
}

@Composable
internal fun currentFabAlignment(): Alignment {
    val position = LocalSettings.current.fabPosition
    return fabAlignment(position.leftHanded, position.centered)
}

internal fun shouldShowScrollToTop(firstVisibleIndex: Int, threshold: Int = 2): Boolean =
    firstVisibleIndex > threshold

@Composable
fun BoxScope.ScrollToTopFab(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    threshold: Int = 2
) {
    ScrollButton(modifier, threshold, { listState.firstVisibleItemIndex }) { listState.scrollToItem(0) }
}

@Composable
fun BoxScope.ScrollToTopFab(
    listState: LazyGridState,
    modifier: Modifier = Modifier,
    threshold: Int = 2
) {
    ScrollButton(modifier, threshold, { listState.firstVisibleItemIndex }) { listState.scrollToItem(0) }
}

@Composable
private fun BoxScope.ScrollButton(
    modifier: Modifier, threshold: Int, firstIndex: () -> Int, scroll: suspend () -> Unit
) {
    val visible by remember(firstIndex, threshold) {
        derivedStateOf { shouldShowScrollToTop(firstIndex(), threshold) }
    }
    if (visible) {
        val scope = rememberCoroutineScope()
        FloatingActionButton(
            onClick = { scope.launch { scroll() } },
            modifier = modifier
                .align(currentFabAlignment())
                .padding(16.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ) {
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "回到顶部")
        }
    }
}
