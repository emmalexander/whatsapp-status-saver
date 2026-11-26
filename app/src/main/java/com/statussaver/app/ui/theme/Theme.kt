package com.statussaver.app.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val TealDark = darkColorScheme(
    primary = Color(0xFF5DCAA5),
    onPrimary = Color(0xFF04342C),
    primaryContainer = Color(0xFF0F6E56),
    onPrimaryContainer = Color(0xFFE1F5EE),
    secondary = Color(0xFF9FE1CB),
    onSecondary = Color(0xFF04342C),
    secondaryContainer = Color(0xFF1F3A33),
    onSecondaryContainer = Color(0xFFD6F2E8),
    background = Color(0xFF121212),
    onBackground = Color(0xFFEDEDED),
    surface = Color(0xFF121212),
    onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = Color(0xFFB8B8B8),
    surfaceContainerLowest = Color(0xFF0D0D0D),
    surfaceContainerLow = Color(0xFF181818),
    surfaceContainer = Color(0xFF1E1E1E),
    surfaceContainerHigh = Color(0xFF242424),
    surfaceContainerHighest = Color(0xFF2E2E2E),
    outline = Color(0xFF444444),
    outlineVariant = Color(0xFF333333),
)

/** Dark-first theme. On Android 12+ the user can opt into wallpaper-based (Material You) colors. */
@Composable
fun StatusSaverTheme(dynamicColor: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(LocalContext.current)
    } else {
        TealDark
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
