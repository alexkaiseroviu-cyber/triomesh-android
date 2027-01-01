package com.triomesh.android.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Background = Color(0xFF08090B)
val Panel = Color(0xFF17191D)
val PanelRaised = Color(0xFF1F2228)
val Accent = Color(0xFF8B5CF6)
val Muted = Color(0xFFA1A1A9)
val Ink = Color(0xFFF7F7F5)

@Composable
fun TriomeshTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Background,
            surface = Panel,
            surfaceVariant = PanelRaised,
            primary = Accent,
            secondary = Muted,
            onBackground = Ink,
            onSurface = Ink,
            onPrimary = Ink,
            onSurfaceVariant = Muted
        ),
        content = content
    )
}
