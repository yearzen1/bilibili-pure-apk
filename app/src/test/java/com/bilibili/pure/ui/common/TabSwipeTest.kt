package com.bilibili.pure.ui.common

import org.junit.Assert.*
import org.junit.Test

class TabSwipeTest {
    private fun swipe(search: Boolean = false) = TabSwipe(8f, if (search) searchSwipeDistance(400f, 1f) else 48f)

    @Test fun detailMovesOneTabInEitherDirection() {
        assertEquals(1, swipe().finish(-55f, 5f))
        assertEquals(-1, swipe().finish(90f, 0f))
        assertEquals(0, swipe().finish(47f, 1f))
    }

    @Test fun searchNeedsAnIntentionalSwipe() {
        assertEquals(0, swipe(true).finish(-60f, 2f))
        assertEquals(1, swipe(true).finish(-88f, 4f))
        assertEquals(-1, swipe(true).finish(390f, 12f))
        assertEquals(160f, searchSwipeDistance(600f, 2f), 0.01f)
        assertEquals(256f, searchSwipeDistance(2000f, 2f), 0.01f)
    }

    @Test fun scrollingCannotBecomeASwipe() {
        val drag = swipe()
        assertFalse(drag.move(2f, 14f))
        assertEquals(0, drag.finish(180f, 35f))
        assertEquals(0, swipe().finish(100f, 55f))
    }

    @Test fun jitterAndReversalDoNotSwitchTabs() {
        val drag = swipe()
        assertFalse(drag.move(1f, 2f))
        assertTrue(drag.move(-120f, 4f))
        assertEquals(0, drag.finish(-9f, 1f))
        assertEquals(0, swipe().apply { move(-70f, 0f) }.finish(90f, 0f))
    }
}
