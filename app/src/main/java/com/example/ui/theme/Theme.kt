package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ClipPilotDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = StudioObsidian,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = StudioEmerald,
    onSecondary = StudioObsidian,
    secondaryContainer = StudioEmeraldContainer,
    onSecondaryContainer = StudioEmerald,
    tertiary = StudioAmber,
    onTertiary = StudioObsidian,
    tertiaryContainer = StudioAmberContainer,
    onTertiaryContainer = StudioAmber,
    error = StudioCrimson,
    onError = TextPrimary,
    errorContainer = StudioCrimsonContainer,
    onErrorContainer = StudioCrimson,
    background = StudioObsidian,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHighlight,
    surfaceContainerHighest = StudioSurfaceHighlight,
    outline = StudioBorder,
    outlineVariant = StudioBorder.copy(alpha = 0.6f)
)

private val ClipPilotShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ClipPilotTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ClipPilotDarkColorScheme,
        typography = ClipPilotTypography,
        shapes = ClipPilotShapes,
        content = content
    )
}
