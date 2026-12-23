package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = PrimaryTeal,
    onPrimary = SurfaceWhite,
    primaryContainer = LightTeal,
    onPrimaryContainer = DarkTeal,
    secondary = DarkTeal,
    onSecondary = SurfaceWhite,
    secondaryContainer = SecondaryContainerTeal,
    onSecondaryContainer = OnSecondaryContainerTeal,
    background = AppBackground,
    onBackground = PrimaryText,
    surface = SurfaceWhite,
    onSurface = PrimaryText,
    surfaceVariant = SurfaceContainerLow,
    onSurfaceVariant = SecondaryText,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = SurfaceContainerLow,
    surfaceContainer = SurfaceWhite,
    surfaceContainerHigh = SurfaceContainerHigh,
    outline = OutlineText,
    outlineVariant = BorderColor,
    error = ErrorRed,
    onError = SurfaceWhite,
    errorContainer = ErrorContainer,
    onErrorContainer = OnErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryTeal,
    onPrimary = SurfaceWhite,
    primaryContainer = DarkTeal,
    onPrimaryContainer = LightTeal,
    secondary = SecondaryContainerTeal,
    onSecondary = DarkTeal,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = SecondaryContainerTeal,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkTextSecondary,
    outlineVariant = DarkBorder,
    error = ErrorRed,
    onError = SurfaceWhite,
    errorContainer = OnErrorContainer,
    onErrorContainer = ErrorContainer
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun AtPosTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
