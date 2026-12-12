package com.muddledsoul.guitartabs.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFFFFC600)
val Background = Color(0xFF121212)
val Panel = Color(0xFF1E1E1E)
val Muted = Color(0xFF9E9E9E)

private val Colors = darkColorScheme(
    primary = Accent,
    onPrimary = Color.Black,
    secondary = Accent,
    onSecondary = Color.Black,
    background = Background,
    onBackground = Color(0xFFEDEDED),
    surface = Background,
    onSurface = Color(0xFFEDEDED),
    surfaceVariant = Panel,
    onSurfaceVariant = Color(0xFFBDBDBD),
    surfaceContainer = Panel,
    surfaceContainerHigh = Panel,
    surfaceContainerLow = Panel,
    outline = Color(0xFF444444),
)

/** Always dark, like a tab site at night. */
@Composable
fun GuitarTabsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
