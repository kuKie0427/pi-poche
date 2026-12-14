package com.pipocket.app.ui.theme

import android.app.Activity
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.pipocket.app.model.ThemeMode

private val LightPalette = lightColorScheme(
    background = Color(0xFFFAF9F6),
    surface = Color(0xFFFAF9F6),
    surfaceVariant = Color(0xFFF1EFE9),
    onBackground = Color(0xFF1C1D20),
    onSurface = Color(0xFF1C1D20),
    onSurfaceVariant = Color(0xFF71747D),
    primary = Color(0xFF2B2D33),
    onPrimary = Color(0xFFFAF9F6),
    outline = Color(0x1414161A),
)

private val DarkPalette = darkColorScheme(
    background = Color(0xFF131417),
    surface = Color(0xFF131417),
    surfaceVariant = Color(0xFF1C1E24),
    onBackground = Color(0xFFE6E7EA),
    onSurface = Color(0xFFE6E7EA),
    onSurfaceVariant = Color(0xFF888C96),
    primary = Color(0xFFE2E4E9),
    onPrimary = Color(0xFF131417),
    outline = Color(0x14FFFFFF),
)

@Composable
fun PiPocketTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = AndroidColor.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = AndroidColor.TRANSPARENT
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(
        colorScheme = if (dark) DarkPalette else LightPalette,
        content = content,
    )
}
