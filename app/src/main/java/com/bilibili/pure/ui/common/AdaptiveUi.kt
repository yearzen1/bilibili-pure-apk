package com.bilibili.pure.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.bilibili.pure.R
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilibili.pure.ui.navigation.*

internal fun gridColumns(width: Int, scale: Float = 1f): Int = when {
    width < 320 || (width < 480 && scale >= 1.5f) -> 1
    width < 550 || (width < 680 && scale > 1.15f) -> 2
    width < 1070 || scale >= 1.5f -> 3
    else -> 4
}

@Composable
fun Brand(compact: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(R.drawable.ic_launcher),
            contentDescription = null,
            modifier = Modifier.size(if (compact) 32.dp else 48.dp)
                .background(Color.White, RoundedCornerShape(25))
                .padding(if (compact) 4.dp else 6.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text("BiliPure", fontSize = if (compact) 23.sp else 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
    }
}

@Composable
fun EmptyPanel(icon: ImageVector, title: String, hint: String, action: String? = null, click: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, Modifier.clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.primaryContainer)
            .padding(18.dp).size(36.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) Button(onClick = click) { Text(action) }
    }
}

@Composable
fun AdaptiveShell(route: String?, navigate: (Screen) -> Unit, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rail = maxWidth >= 600.dp
        val destinations = if (rail) railItems else bottomNavItems
        val visible = destinations.any { it.route == route }
        val colors = MaterialTheme.colorScheme
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f)) {
                if (visible && rail) {
                    Column(Modifier.width(72.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        destinations.forEach { item ->
                            val selected = item.route == route
                            NavigationRailItem(selected, { navigate(item) },
                                icon = { Icon(item.icon, null) }, label = { Text(item.label) },
                                colors = NavigationRailItemDefaults.colors(selectedIconColor = colors.primary,
                                    selectedTextColor = colors.primary, indicatorColor = colors.primaryContainer))
                        }
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(colors.outlineVariant))
                }
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            }
            if (visible && !rail) {
                HorizontalDivider()
                NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp,
                    modifier = Modifier.heightIn(min = 60.dp, max = 72.dp)) {
                    destinations.forEach { item ->
                        NavigationBarItem(item.route == route, { navigate(item) },
                            icon = { Icon(item.icon, null) }, label = { Text(item.label) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = colors.primary,
                                selectedTextColor = colors.primary, indicatorColor = colors.primaryContainer))
                    }
                }
            }
        }
    }
}
