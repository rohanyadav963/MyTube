package com.mytube.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MyTubeDarkColorScheme = darkColorScheme(
    primary = YouTubeRed,
    onPrimary = Color.White,
    primaryContainer = YouTubeRedDark,
    onPrimaryContainer = Color.White,
    secondary = YouTubeTextPrimary,
    onSecondary = YouTubeBackground,
    secondaryContainer = YouTubeSurfaceVariant,
    onSecondaryContainer = YouTubeTextPrimary,
    background = YouTubeBackground,
    onBackground = YouTubeTextPrimary,
    surface = YouTubeSurface,
    onSurface = YouTubeTextPrimary,
    surfaceVariant = YouTubeSurfaceElevated,
    onSurfaceVariant = YouTubeTextSecondary,
    surfaceContainerLowest = YouTubeBackground,
    surfaceContainerLow = YouTubeSurface,
    surfaceContainer = YouTubeSurfaceElevated,
    surfaceContainerHigh = YouTubeSurfaceVariant,
    outline = YouTubeBorder,
    outlineVariant = YouTubeSurfaceVariant,
    error = DangerRed,
    onError = Color.White
)

@Composable
fun MyTubeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MyTubeDarkColorScheme,
        typography = MyTubeTypography,
        content = content
    )
}
