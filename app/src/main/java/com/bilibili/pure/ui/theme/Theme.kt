package com.bilibili.pure.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Typography
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.toArgb

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFFFA407A), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE7EF), onPrimaryContainer = Color(0xFFBC0E47),
    secondary = Color(0xFFB71B50), secondaryContainer = Color(0xFFFFE7EF),
    onSecondaryContainer = Color(0xFFBC0E47),
    surface = Color.White, background = Color.White, surfaceTint = Color.Transparent,
    onBackground = Color(0xFF181E2B), onSurface = Color(0xFF181E2B),
    surfaceVariant = Color(0xFFF3F4F7), onSurfaceVariant = Color(0xFF626878),
    outline = Color(0xFF858B99), outlineVariant = Color(0xFFE8EAF0)
)
private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF81A7), onPrimary = Color(0xFF40001A),
    primaryContainer = Color(0xFF532437), onPrimaryContainer = Color(0xFFFFB1C9),
    secondary = Color(0xFFFF98B7), secondaryContainer = Color(0xFF542536),
    onSecondaryContainer = Color(0xFFFFBCD1),
    surface = Color(0xFF17181C), background = Color(0xFF17181C), surfaceTint = Color.Transparent,
    onBackground = Color(0xFFF4F5FA), onSurface = Color(0xFFF4F5FA),
    surfaceVariant = Color(0xFF282A31), onSurfaceVariant = Color(0xFFBEC1CF),
    outline = Color(0xFF8A8D9B), outlineVariant = Color(0xFF383B44)
)
private val baseline = Typography()
private val appType = Typography(
    headlineSmall = baseline.headlineSmall.copy(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    titleLarge = baseline.titleLarge.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold),
    titleMedium = baseline.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = baseline.titleSmall.copy(fontWeight = FontWeight.SemiBold)
)

const val THEME_FOLLOW_SYSTEM = 0
const val THEME_LIGHT = 1
const val THEME_DARK = 2

val themeModeLabels = mapOf(
    THEME_FOLLOW_SYSTEM to "跟随系统",
    THEME_LIGHT to "浅色（白天）",
    THEME_DARK to "深色（黑夜）"
)

fun resolveDarkTheme(themeMode: Int, systemDark: Boolean): Boolean = when (themeMode) {
    THEME_LIGHT -> false
    THEME_DARK -> true
    else -> systemDark
}

fun themeRowTitle(dark: Boolean): String = if (dark) "深色模式" else "浅色模式"

@Composable
fun BilibiliPureTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? android.app.Activity)?.window?.let { window ->
            window.statusBarColor = colorScheme.surface.toArgb()
            window.navigationBarColor = colorScheme.surface.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialTheme(
        typography = appType,
        colorScheme = colorScheme,
        content = content
    )
}
