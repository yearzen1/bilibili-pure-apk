package com.bilibili.pure.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

internal fun canSwitchPair(second: Boolean, step: Int) = step == (if (second) -1 else 1)

internal fun Modifier.swipeTabPair(enabled: Boolean, second: Boolean, onSwitch: () -> Unit): Modifier =
    if (!enabled) this else swipeTabs(second) { step ->
        if (canSwitchPair(second, step)) onSwitch()
    }

internal fun searchSwipeDistance(width: Float, density: Float) =
    (width * .22f).coerceIn(80f * density, 128f * density)

internal class TabSwipe(private val slop: Float, private val distance: Float) {
    // Lock the first deliberate direction so a scrolling list cannot turn into a tab swipe.
    private var direction: Int? = null

    fun move(dx: Float, dy: Float): Boolean {
        if (direction == null && maxOf(abs(dx), abs(dy)) >= slop) {
            direction = when {
                abs(dx) <= abs(dy) * 2 -> 0
                dx < 0 -> 1
                else -> -1
            }
        }
        return (direction ?: 0) != 0
    }

    fun finish(dx: Float, dy: Float): Int {
        if (!move(dx, dy) || abs(dx) <= abs(dy) * 2) return 0
        val step = direction ?: return 0
        return if (-dx * step >= distance) step else 0
    }
}

internal fun Modifier.swipeTabs(key: Any, search: Boolean = false, onStep: (Int) -> Unit) =
    pointerInput(key, search) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val distance = if (search) searchSwipeDistance(size.width.toFloat(), density) else 48f * density
            val swipe = TabSwipe(viewConfiguration.touchSlop, distance)
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.singleOrNull() ?: break
                if (change.id != down.id || change.isConsumed) break
                val delta = change.position - down.position
                if (swipe.move(delta.x, delta.y)) change.consume()
                if (!change.pressed) {
                    val step = swipe.finish(delta.x, delta.y)
                    if (step != 0) onStep(step)
                    break
                }
            }
        }
    }
