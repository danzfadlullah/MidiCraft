package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkNeonStudioScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = ObsidianBg,
    primaryContainer = NeonCyanMuted,
    onPrimaryContainer = TextPrimary,
    secondary = NeonViolet,
    onSecondary = TextPrimary,
    secondaryContainer = NeonVioletMuted,
    onSecondaryContainer = TextPrimary,
    tertiary = TrackAmber,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlatePanel,
    onSurface = TextPrimary,
    surfaceVariant = RackCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlatePanel,
    surfaceContainer = RackCard,
    surfaceContainerHigh = ElevatedCard,
    outline = GridLine,
    outlineVariant = GridBarLine,
    error = NeonCrimson,
    onError = Color.White,
    errorContainer = NeonCrimsonMuted,
    onErrorContainer = Color(0xFFFFD9DF),
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun SynthGridTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = DarkNeonStudioScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content,
    )
}
