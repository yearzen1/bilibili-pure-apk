package com.bilibili.pure.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerRouteTest {
    @Test fun mobileConsentIsExplicitAndConfinedToOneNavigation() {
        assertEquals("player/BV1?mobileApproved=true", Routes.player("BV1", mobileApproved = true))
        assertEquals("player/BV1", Routes.player("BV1"))
        assertEquals("player/BV1/10", Routes.player("BV1", 10))
        assertEquals("download/BV1/10", Routes.downloadPlay("BV1", 10))
    }
}
