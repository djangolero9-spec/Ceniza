package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TacticalDarkColorScheme = darkColorScheme(
    primary = RadarEmerald,
    onPrimary = RadarVoid,
    primaryContainer = RadarEmeraldDark,
    onPrimaryContainer = RadarEmerald,
    secondary = AlliedCyan,
    onSecondary = RadarVoid,
    secondaryContainer = AlliedCyanDark,
    onSecondaryContainer = AlliedCyan,
    tertiary = OrdnanceAmber,
    onTertiary = RadarVoid,
    tertiaryContainer = OrdnanceAmberDark,
    onTertiaryContainer = OrdnanceAmber,
    error = OutbreakCrimson,
    onError = TextPrimary,
    errorContainer = OutbreakCrimsonDark,
    onErrorContainer = OutbreakCrimson,
    background = RadarVoid,
    onBackground = TextPrimary,
    surface = CommandSurface,
    onSurface = TextPrimary,
    surfaceVariant = CommandSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = RadarVoid,
    surfaceContainerLow = CommandSurface,
    surfaceContainer = CommandSurfaceElevated,
    surfaceContainerHigh = CommandSurfaceHigh,
    outline = TacticalOutlineBright,
    outlineVariant = TacticalOutline
)

val TacticalShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun BroteCeroTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TacticalDarkColorScheme,
        typography = BroteCeroTypography,
        shapes = TacticalShapes,
        content = content
    )
}
