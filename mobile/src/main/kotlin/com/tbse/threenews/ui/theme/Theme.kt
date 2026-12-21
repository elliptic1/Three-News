package com.tbse.threenews.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AmbientDarkColors = darkColorScheme(
    primary = Color(0xFF7CB4FF),
    onPrimary = Color(0xFF061B36),
    primaryContainer = Color(0xFF1A355C),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Color(0xFF9BB1CE),
    background = Color(0xFF0B0D12),
    onBackground = Color(0xFFF3F5F9),
    surface = Color(0xFF121620),
    onSurface = Color(0xFFF3F5F9),
    surfaceVariant = Color(0xFF1D2330),
    onSurfaceVariant = Color(0xFFB3BDCE),
    outline = Color(0xFF343E52),
)

@Composable
fun ThreeNewsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AmbientDarkColors,
        content = content,
    )
}
