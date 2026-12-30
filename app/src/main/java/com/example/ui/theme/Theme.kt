package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val VoxeliaColorScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = VoidBackdrop,
    secondary = AmberWarm,
    onSecondary = VoidBackdrop,
    tertiary = SakuraPink,
    background = VoidBackdrop,
    onBackground = TextPrimary,
    surface = GlassBgStrong,
    onSurface = TextPrimary,
    surfaceVariant = GlassBg,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    error = DangerBreak,
)

@Composable
fun VoxeliaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VoxeliaColorScheme,
        typography = VoxeliaTypography,
        content = content,
    )
}
