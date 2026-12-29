package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Emerald600,
    onPrimary = Color.White,
    primaryContainer = Emerald100,
    onPrimaryContainer = Emerald900,
    secondary = Emerald700,
    onSecondary = Color.White,
    secondaryContainer = Emerald50,
    onSecondaryContainer = Emerald800,
    tertiary = Sky600,
    onTertiary = Color.White,
    tertiaryContainer = Sky100,
    onTertiaryContainer = Slate900,
    background = Slate50,
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate600,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFCFB),
    surfaceContainer = Slate50,
    surfaceContainerHigh = Emerald50,
    surfaceContainerHighest = Slate100,
    outline = Slate300,
    outlineVariant = Slate200,
    error = Rose600,
    onError = Color.White,
    errorContainer = Rose50,
    onErrorContainer = Rose600
)

private val DarkColors = darkColorScheme(
    primary = Emerald400,
    onPrimary = Emerald950,
    primaryContainer = Color(0xFF0A3A2B),
    onPrimaryContainer = Emerald100,
    secondary = Emerald500,
    onSecondary = Emerald950,
    secondaryContainer = Color(0xFF0C2E24),
    onSecondaryContainer = Emerald100,
    tertiary = Color(0xFF38BDF8),
    onTertiary = Slate950,
    tertiaryContainer = Color(0xFF0C2A44),
    onTertiaryContainer = Sky100,
    background = Color(0xFF081110),
    onBackground = Color(0xFFEAF4F1),
    surface = Color(0xFF0E1A18),
    onSurface = Color(0xFFEAF4F1),
    surfaceVariant = Color(0xFF162623),
    onSurfaceVariant = Color(0xFF9EB5AF),
    surfaceContainerLowest = Color(0xFF050B0A),
    surfaceContainerLow = Color(0xFF0E1A18),
    surfaceContainer = Color(0xFF12211E),
    surfaceContainerHigh = Color(0xFF182B27),
    surfaceContainerHighest = Color(0xFF1F3631),
    outline = Color(0xFF2D4A43),
    outlineVariant = Color(0xFF1D3530),
    error = Color(0xFFFB7185),
    onError = Color(0xFF4C0519),
    errorContainer = Color(0xFF3F121D),
    onErrorContainer = Color(0xFFFDA4AF)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ApkStudioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
