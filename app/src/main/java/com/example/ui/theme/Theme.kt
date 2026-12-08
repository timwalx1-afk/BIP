package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BipDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = ObsidianBlack,
    primaryContainer = ElectricBlueDim,
    onPrimaryContainer = TextPrimary,
    secondary = PlasmaPurple,
    onSecondary = TextPrimary,
    secondaryContainer = DeepViolet,
    onSecondaryContainer = NeonLavender,
    tertiary = NeonLavender,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = DeepSpace,
    onSurface = TextPrimary,
    surfaceVariant = MidnightSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = MidnightSurface,
    surfaceContainerHigh = MidnightElevated,
    outline = BorderHairline,
    outlineVariant = BorderHairline,
    error = CoralError,
    onError = TextPrimary
)

val BipShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun BipTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BipDarkColorScheme,
        typography = BipTypography,
        shapes = BipShapes,
        content = content
    )
}
