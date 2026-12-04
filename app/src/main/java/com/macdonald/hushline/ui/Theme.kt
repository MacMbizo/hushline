package com.macdonald.hushline.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF1F4E78),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5EFEB),
    onPrimaryContainer = Color(0xFF07403B),
    tertiaryContainer = Color(0xFFFBE7C6),
    onTertiaryContainer = Color(0xFF5A3200),
    background = Color(0xFFF7F9FB),
    onBackground = Color(0xFF17212B),
    surface = Color(0xFFF7F9FB),
    onSurface = Color(0xFF17212B),
    onSurfaceVariant = Color(0xFF465563),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9CC8EE),
    onPrimary = Color(0xFF06304F),
    primaryContainer = Color(0xFF0B4A44),
    onPrimaryContainer = Color(0xFFC6F0EA),
    tertiaryContainer = Color(0xFF5A3A0A),
    onTertiaryContainer = Color(0xFFFBE7C6),
    background = Color(0xFF10171E),
    onBackground = Color(0xFFE2E8EE),
    surface = Color(0xFF10171E),
    onSurface = Color(0xFFE2E8EE),
    onSurfaceVariant = Color(0xFFB4C1CD),
)

@Composable
fun HushlineTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
