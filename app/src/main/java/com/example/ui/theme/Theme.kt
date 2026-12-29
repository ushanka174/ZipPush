package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ZipPushDarkColorScheme = darkColorScheme(
    primary = PushAccent,
    onPrimary = PushAccentOn,
    primaryContainer = SuccessBannerBg,
    onPrimaryContainer = StatusAddedInk,
    secondary = NeutralControlActive,
    onSecondary = InkPrimary,
    secondaryContainer = SurfaceInput,
    onSecondaryContainer = InkPrimary,
    tertiary = InkSecondary,
    onTertiary = VoidBg,
    background = VoidBg,
    onBackground = InkPrimary,
    surface = VoidBg,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceInput,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = VoidBg,
    surfaceContainerLow = SurfaceElevated,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceInput,
    surfaceContainerHighest = NeutralControlActive,
    outline = HairlineStrong,
    outlineVariant = HairlineDivider,
    error = ErrorInk,
    onError = VoidBg,
    errorContainer = ErrorBg,
    onErrorContainer = ErrorInk,
)

private val ZipPushShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

@Composable
fun ZipPushTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = ZipPushDarkColorScheme,
        typography = ZipPushTypography,
        shapes = ZipPushShapes,
        content = content,
    )
}
