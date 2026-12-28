package com.bilibili.pure.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    data object Search : Screen("search", "搜索", Icons.Default.Search)
    data object History : Screen(Routes.HISTORY, "历史", Icons.Outlined.History)
    data object Downloads : Screen(Routes.DOWNLOADS, "下载", Icons.Outlined.FileDownload)
    data object Favorites : Screen(Routes.FAVORITES, "收藏", Icons.Outlined.StarBorder)
    data object Profile : Screen("profile", "我的", Icons.Outlined.PersonOutline)
}

object Routes {
    const val DETAIL = "detail/{bvid}"
    const val PLAYER = "player/{bvid}?mobileApproved={mobileApproved}"
    const val PLAYER_CID = "player/{bvid}/{cid}?mobileApproved={mobileApproved}"
    const val DOWNLOAD_PLAY = "download/{bvid}/{cid}"
    const val LOGIN = "login"
    const val HISTORY = "history"
    const val CHANNEL = "channel/{mid}"
    const val FAVORITES = "favorites"
    const val FOLLOWING = "following"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"
    const val NOTE = "note/{cvid}"

    fun detail(bvid: String): String {
        if (bvid.isBlank()) throw IllegalArgumentException("BVID cannot be empty")
        return "detail/$bvid"
    }
    fun note(cvid: String): String {
        return "note/$cvid"
    }
    fun player(bvid: String, cid: Long? = null, mobileApproved: Boolean = false): String {
        if (bvid.isBlank()) throw IllegalArgumentException("BVID cannot be empty")
        val path = if (cid != null) "player/$bvid/$cid" else "player/$bvid"
        return if (mobileApproved) "$path?mobileApproved=true" else path
    }
    fun downloadPlay(bvid: String, cid: Long): String {
        if (bvid.isBlank()) throw IllegalArgumentException("BVID cannot be empty")
        return "download/$bvid/$cid"
    }
    fun channel(mid: Long) = "channel/$mid"
}

val bottomNavItems = listOf(Screen.Search, Screen.History, Screen.Downloads, Screen.Profile)
val railItems = listOf(Screen.Search, Screen.History, Screen.Favorites, Screen.Downloads, Screen.Profile)
