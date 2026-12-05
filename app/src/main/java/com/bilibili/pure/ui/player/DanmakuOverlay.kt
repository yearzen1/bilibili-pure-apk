package com.bilibili.pure.ui.player

import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.bilibili.pure.data.local.AppSettings
import com.bilibili.pure.data.model.DanmakuItem
import com.bilibili.pure.ui.player.danmaku.DanmakuLayout
import kotlinx.coroutines.delay

/**
 * 播放器弹幕覆盖层。
 *
 * - 位置直接读取 [Player.currentPosition]，因此暂停、seek、倍速都自动同步。
 * - 只绘制当前时间段窗口内的弹幕，轨道分配在数据/尺寸变化时预计算。
 */
@Composable
fun DanmakuOverlay(
    player: Player,
    segments: Map<Int, List<DanmakuItem>>,
    isPlaying: Boolean,
    durationMs: Long,
    videoAspectRatio: Float,
    pageCid: Long,
    onRequestSegment: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!AppSettings.danmakuEnabled) return

    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val positionMs = remember { mutableLongStateOf(0L) }
    val baseTextPx = with(density) { 10.sp.toPx() } * AppSettings.danmakuTextScale
    val gapPx = with(density) { 12.dp.toPx() }
    val areaRatio = AppSettings.danmakuAreaRatio
    val opacity = AppSettings.danmakuOpacity
    val content = remember(canvasSize, videoAspectRatio) {
        DanmakuLayout.contentBox(
            containerWidthPx = canvasSize.width.toFloat(),
            containerHeightPx = canvasSize.height.toFloat(),
            videoAspectRatio = videoAspectRatio
        )
    }

    val plan = remember(segments, content, baseTextPx, gapPx, areaRatio) {
        buildRenderPlan(
            segments = segments,
            widthPx = content.widthPx,
            heightPx = content.heightPx,
            baseTextPx = baseTextPx,
            gapPx = gapPx,
            areaRatio = areaRatio
        )
    }
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT
            isSubpixelText = true
        }
    }

    // 播放时约 60fps 读取播放位置，暂停时低频轮询（seek 后也能及时刷新）。
    LaunchedEffect(player, isPlaying) {
        if (isPlaying) {
            while (true) {
                positionMs.longValue = runCatching { player.currentPosition }.getOrDefault(0L)
                delay(16L)
            }
        } else {
            while (true) {
                positionMs.longValue = runCatching { player.currentPosition }.getOrDefault(0L)
                delay(200L)
            }
        }
    }

    val currentSegments by rememberUpdatedState(segments)
    val currentRequest by rememberUpdatedState(onRequestSegment)
    LaunchedEffect(player, durationMs, pageCid) {
        var lastRequestIndex = -1
        var lastRequestAt = 0L
        var lastPrefetchIndex = -1
        var lastPrefetchAt = 0L
        while (true) {
            val position = runCatching { player.currentPosition }.getOrDefault(0L)
            val index = DanmakuLayout.segmentIndex(position)
            val now = SystemClock.uptimeMillis()

            if (index !in currentSegments && (index != lastRequestIndex || now - lastRequestAt >= RETRY_MS)) {
                currentRequest(index)
                lastRequestIndex = index
                lastRequestAt = now
            }

            val boundary = index * DanmakuLayout.SEGMENT_DURATION_MS
            val canPrefetch = durationMs <= 0L || position + PREFETCH_AHEAD_MS < durationMs
            if (canPrefetch && position >= boundary - PREFETCH_AHEAD_MS) {
                val next = index + 1
                if (next !in currentSegments &&
                    (next != lastPrefetchIndex || now - lastPrefetchAt >= RETRY_MS)
                ) {
                    currentRequest(next)
                    lastPrefetchIndex = next
                    lastPrefetchAt = now
                }
            }
            delay(500L)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = it }
    ) {
        if (!AppSettings.danmakuEnabled) return@Canvas
        if (content.widthPx <= 1f || content.heightPx <= 1f) return@Canvas
        val segment = plan[DanmakuLayout.segmentIndex(positionMs.longValue)] ?: return@Canvas
        val width = content.widthPx
        val height = content.heightPx
        val left = (size.width - width) / 2f
        val top = (size.height - height) / 2f
        val areaHeight = (height * AppSettings.danmakuAreaRatio).coerceAtLeast(1f)
        val laneHeight = (baseTextPx * 1.6f).coerceAtLeast(1f)
        val now = positionMs.longValue

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.clipRect(left, top, left + width, top + height)
            native.translate(left, top)

            drawScroll(
                canvas = native,
                paint = paint,
                segment = segment,
                positionMs = now,
                screenWidth = width,
                laneHeight = laneHeight,
                opacity = opacity
            )
            drawFixed(
                canvas = native,
                paint = paint,
                items = segment.topItems,
                times = segment.topTimes,
                positionMs = now,
                screenWidth = width,
                areaHeight = areaHeight,
                laneHeight = laneHeight,
                opacity = opacity,
                fromBottom = false
            )
            drawFixed(
                canvas = native,
                paint = paint,
                items = segment.bottomItems,
                times = segment.bottomTimes,
                positionMs = now,
                screenWidth = width,
                areaHeight = areaHeight,
                laneHeight = laneHeight,
                opacity = opacity,
                fromBottom = true
            )

            native.restore()
        }
    }
}

private data class RenderItem(
    val source: DanmakuItem,
    val lane: Int,
    val widthPx: Float,
    val textSizePx: Float
)

private data class RenderSegment(
    val scrollTimes: LongArray,
    val scrollItems: List<RenderItem>,
    val topTimes: LongArray,
    val topItems: List<RenderItem>,
    val bottomTimes: LongArray,
    val bottomItems: List<RenderItem>
)

private fun buildRenderPlan(
    segments: Map<Int, List<DanmakuItem>>,
    widthPx: Float,
    heightPx: Float,
    baseTextPx: Float,
    gapPx: Float,
    areaRatio: Float
): Map<Int, RenderSegment> {
    if (widthPx <= 1f || heightPx <= 1f) return emptyMap()

    val laneHeight = (baseTextPx * 1.6f).coerceAtLeast(1f)
    val areaHeight = (heightPx * areaRatio).coerceAtLeast(laneHeight)
    val laneCount = (areaHeight / laneHeight).toInt().coerceIn(1, 30)
    val fixedLaneCount = (laneCount / 2).coerceAtLeast(1)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    val result = HashMap<Int, RenderSegment>()
    for ((index, sourceItems) in segments) {
        val scroll = ArrayList<RenderItem>()
        val top = ArrayList<RenderItem>()
        val bottom = ArrayList<RenderItem>()

        for (item in sourceItems) {
            if (item.timeMs < 0L || item.text.isBlank()) continue
            val factor = (item.fontSize.coerceIn(12, 64) / 25f).coerceIn(0.7f, 1.5f)
            val textSize = (baseTextPx * factor).coerceAtLeast(1f)
            paint.textSize = textSize
            val width = paint.measureText(item.text).coerceAtLeast(1f)
            val render = RenderItem(item, -1, width, textSize)
            when (item.mode) {
                1, 2, 3, 6 -> scroll.add(render)
                4 -> bottom.add(render)
                5 -> top.add(render)
            }
        }

        scroll.sortBy { it.source.timeMs }
        top.sortBy { it.source.timeMs }
        bottom.sortBy { it.source.timeMs }

        val scrollLanes = DanmakuLayout.assignScrollLanes(
            timesMs = LongArray(scroll.size) { scroll[it].source.timeMs },
            widthsPx = FloatArray(scroll.size) { scroll[it].widthPx },
            laneCount = laneCount,
            screenWidthPx = widthPx,
            durationMs = DanmakuLayout.SCROLL_DURATION_MS,
            gapPx = gapPx
        )
        val topLanes = DanmakuLayout.assignFixedLanes(
            timesMs = LongArray(top.size) { top[it].source.timeMs },
            laneCount = fixedLaneCount,
            durationMs = DanmakuLayout.FIXED_DURATION_MS,
            gapMs = FIXED_GAP_MS
        )
        val bottomLanes = DanmakuLayout.assignFixedLanes(
            timesMs = LongArray(bottom.size) { bottom[it].source.timeMs },
            laneCount = fixedLaneCount,
            durationMs = DanmakuLayout.FIXED_DURATION_MS,
            gapMs = FIXED_GAP_MS
        )

        result[index] = RenderSegment(
            scrollTimes = LongArray(scroll.size) { scroll[it].source.timeMs },
            scrollItems = scroll.mapIndexed { i, item -> item.copy(lane = scrollLanes[i]) },
            topTimes = LongArray(top.size) { top[it].source.timeMs },
            topItems = top.mapIndexed { i, item -> item.copy(lane = topLanes[i]) },
            bottomTimes = LongArray(bottom.size) { bottom[it].source.timeMs },
            bottomItems = bottom.mapIndexed { i, item -> item.copy(lane = bottomLanes[i]) }
        )
    }
    return result
}

private fun drawScroll(
    canvas: android.graphics.Canvas,
    paint: Paint,
    segment: RenderSegment,
    positionMs: Long,
    screenWidth: Float,
    laneHeight: Float,
    opacity: Float
) {
    val start = DanmakuLayout.firstVisibleIndex(
        segment.scrollTimes,
        positionMs,
        DanmakuLayout.SCROLL_DURATION_MS
    )
    for (i in start until segment.scrollItems.size) {
        val item = segment.scrollItems[i]
        if (item.source.timeMs > positionMs) break
        if (item.lane < 0) continue

        val x = if (item.source.mode == 6) {
            val progress = ((positionMs - item.source.timeMs).toFloat() /
                DanmakuLayout.SCROLL_DURATION_MS).coerceIn(0f, 1f)
            -item.widthPx + progress * (screenWidth + item.widthPx)
        } else {
            DanmakuLayout.scrollX(
                timeMs = item.source.timeMs,
                positionMs = positionMs,
                widthPx = item.widthPx,
                screenWidthPx = screenWidth,
                durationMs = DanmakuLayout.SCROLL_DURATION_MS
            )
        }
        if (x > screenWidth || x + item.widthPx < 0f) continue

        val baseline = laneBaseline(item.lane, laneHeight, item.textSizePx, paint)
        drawText(canvas, paint, item, x, baseline, opacity)
    }
}

private fun drawFixed(
    canvas: android.graphics.Canvas,
    paint: Paint,
    items: List<RenderItem>,
    times: LongArray,
    positionMs: Long,
    screenWidth: Float,
    areaHeight: Float,
    laneHeight: Float,
    opacity: Float,
    fromBottom: Boolean
) {
    val start = DanmakuLayout.firstVisibleIndex(
        times,
        positionMs,
        DanmakuLayout.FIXED_DURATION_MS
    )
    for (i in start until items.size) {
        val item = items[i]
        if (item.source.timeMs > positionMs) break
        if (positionMs - item.source.timeMs >= DanmakuLayout.FIXED_DURATION_MS) continue
        if (item.lane < 0) continue

        val x = (screenWidth - item.widthPx) / 2f
        val laneTop = if (fromBottom) {
            areaHeight - (item.lane + 1) * laneHeight
        } else {
            item.lane * laneHeight
        }
        val baseline = laneTop + laneBaselineOffset(laneHeight, item.textSizePx, paint)
        drawText(canvas, paint, item, x, baseline, opacity)
    }
}

private fun laneBaseline(lane: Int, laneHeight: Float, textSize: Float, paint: Paint): Float =
    lane * laneHeight + laneBaselineOffset(laneHeight, textSize, paint)

private fun laneBaselineOffset(laneHeight: Float, textSize: Float, paint: Paint): Float {
    paint.textSize = textSize
    val metrics = paint.fontMetrics
    return (laneHeight - (metrics.descent - metrics.ascent)) / 2f - metrics.ascent
}

private fun drawText(
    canvas: android.graphics.Canvas,
    paint: Paint,
    item: RenderItem,
    x: Float,
    baseline: Float,
    opacity: Float
) {
    val alpha = (opacity.coerceIn(0f, 1f) * 255f).toInt()
    paint.textSize = item.textSizePx

    paint.style = Paint.Style.STROKE
    paint.strokeWidth = (item.textSizePx * 0.08f).coerceAtLeast(2f)
    paint.color = android.graphics.Color.BLACK
    paint.alpha = (alpha * 0.85f).toInt()
    canvas.drawText(item.source.text, x, baseline, paint)

    paint.style = Paint.Style.FILL
    paint.color = 0xFF000000.toInt() or (item.source.color and 0xFFFFFF)
    paint.alpha = alpha
    canvas.drawText(item.source.text, x, baseline, paint)
}

private const val RETRY_MS = 5_000L
private const val PREFETCH_AHEAD_MS = 20_000L
private const val FIXED_GAP_MS = 150L
