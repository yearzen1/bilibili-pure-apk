package com.bilibili.pure.ui.common

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommonUiLogicTest {
    @Test
    fun centeredFabKeepsPhysicalSide() {
        for (layout in LayoutDirection.values()) {
            for (left in listOf(true, false)) {
                val offset = fabAlignment(left, centered = true)
                    .align(IntSize(40, 40), IntSize(360, 640), layout)
                assertEquals(if (left) 0 else 320, offset.x)
                assertEquals(300, offset.y)
            }
        }
    }

    @Test
    fun fabStaysInChosenPhysicalCorner() {
        for (layout in LayoutDirection.values()) {
            val button = IntSize(40, 40)
            val panel = IntSize(360, 640)
            val left = fabAlignment(true).align(button, panel, layout)
            val right = fabAlignment(false).align(button, panel, layout)
            assertEquals(0, left.x)
            assertEquals(320, right.x)
            assertEquals(600, left.y)
            assertEquals(600, right.y)
        }
    }


    @Test
    fun scrollFabHiddenAtTop() {
        assertFalse(shouldShowScrollToTop(firstVisibleIndex = 0))
    }

    @Test
    fun scrollFabHiddenBelowThreshold() {
        assertFalse(shouldShowScrollToTop(firstVisibleIndex = 2))
    }

    @Test
    fun scrollFabShownAboveThreshold() {
        assertTrue(shouldShowScrollToTop(firstVisibleIndex = 3))
    }

    @Test
    fun scrollFabRespectsCustomThreshold() {
        assertFalse(shouldShowScrollToTop(firstVisibleIndex = 5, threshold = 6))
        assertTrue(shouldShowScrollToTop(firstVisibleIndex = 6, threshold = 6).not())
        assertTrue(shouldShowScrollToTop(firstVisibleIndex = 7, threshold = 6))
    }

    @Test
    fun normalizeQueryTrimsWhitespace() {
        assertEquals("hello", normalizeSearchQuery("  hello  "))
    }

    @Test
    fun normalizeQueryBlankReturnsNull() {
        assertNull(normalizeSearchQuery(""))
        assertNull(normalizeSearchQuery("   "))
        assertNull(normalizeSearchQuery("\t \n"))
    }

    @Test
    fun normalizeQueryKeepsPlainValue() {
        assertEquals("鹿野", normalizeSearchQuery("鹿野"))
    }
}
