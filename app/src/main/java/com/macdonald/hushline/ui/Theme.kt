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
    secondaryContainer = Color(0xFFD7E5F1),
    onSecondaryContainer = Color(0xFF1F4E78),
    tertiaryContainer = Color(0xFFFBE7C6),
    onTertiaryContainer = Color(0xFF5A3200),
    background = Color(0xFFF7F9FB),
    onBackground = Color(0xFF17212B),
    surface = Color(0xFFF7F9FB),
    onSurface = Color(0xFF17212B),
    onSurfaceVariant = Color(0xFF465563),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F5F8),
    surfaceContainer = Color(0xFFECF1F5),
    surfaceContainerHigh = Color(0xFFE9EFF4),
    surfaceContainerHighest = Color(0xFFDFE6ED),
    outline = Color(0xFF6B7986),
    outlineVariant = Color(0xFFDCE3EA),
    inverseSurface = Color(0xFF24313D),
    inverseOnSurface = Color(0xFFEEF2F6),
    inversePrimary = Color(0xFF5FD6C8),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9CC8EE),
    onPrimary = Color(0xFF06304F),
    primaryContainer = Color(0xFF0B4A44),
    onPrimaryContainer = Color(0xFFC6F0EA),
    secondaryContainer = Color(0xFF1F3D57),
    onSecondaryContainer = Color(0xFFD7E5F1),
    tertiaryContainer = Color(0xFF5A3A0A),
    onTertiaryContainer = Color(0xFFFBE7C6),
    background = Color(0xFF10171E),
    onBackground = Color(0xFFE2E8EE),
    surface = Color(0xFF10171E),
    onSurface = Color(0xFFE2E8EE),
    onSurfaceVariant = Color(0xFFB4C1CD),
    surfaceContainerLowest = Color(0xFF0B1116),
    surfaceContainerLow = Color(0xFF161F28),
    surfaceContainer = Color(0xFF1A242E),
    surfaceContainerHigh = Color(0xFF212D38),
    surfaceContainerHighest = Color(0xFF2C3946),
    outline = Color(0xFF8593A0),
    outlineVariant = Color(0xFF2C3946),
    inverseSurface = Color(0xFFE2E8EE),
    inverseOnSurface = Color(0xFF17212B),
    inversePrimary = Color(0xFF1F4E78),
)

@Composable
fun HushlineTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
