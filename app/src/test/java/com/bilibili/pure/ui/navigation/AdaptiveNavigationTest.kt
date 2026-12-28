package com.bilibili.pure.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveNavigationTest {
    @Test fun gridAdaptsToUsableWidthAndLargeText() {
        assertEquals(listOf(1, 2, 2, 3, 3, 4), listOf(290, 360, 520, 567, 840, 1200).map {
            com.bilibili.pure.ui.common.gridColumns(it)
        })
        assertEquals(2, com.bilibili.pure.ui.common.gridColumns(567, 1.25f))
        assertEquals(1, com.bilibili.pure.ui.common.gridColumns(390, 1.6f))
    }

    @Test fun phoneHasFourPrimaryDestinations() {
        assertEquals(listOf("search", "history", "downloads", "profile"), bottomNavItems.map { it.route })
    }

    @Test fun browseScreensFollowDeviceRotation() {
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        check("android:screenOrientation=\"portrait\"" !in manifest)
    }
}
