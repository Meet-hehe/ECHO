package com.echo.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = AccentPrimary,
    onPrimary = TextPrimary,
    primaryContainer = SurfaceSecondary,
    onPrimaryContainer = SoftHighlight,
    secondary = AccentSecondary,
    onSecondary = Color.Black,
    secondaryContainer = SurfacePrimary,
    onSecondaryContainer = TextSecondary,
    tertiary = SoftHighlight,
    onTertiary = SurfacePrimary,
    background = Background,
    onBackground = TextPrimary,
    surface = SurfacePrimary,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceSecondary,
    onSurfaceVariant = TextSecondary,
    outline = Border,
    error = Error,
    onError = Color.White
)

@Composable
fun ECHOTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        shapes = Shapes,
        content = content
    )
}
