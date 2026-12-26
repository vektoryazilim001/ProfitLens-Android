package com.profitlens.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.isSystemInDarkTheme

private val DarkColors = darkColorScheme(
    primary = ProfitLensPalette.Violet,
    onPrimary = ProfitLensPalette.Night,
    secondary = ProfitLensPalette.Teal,
    onSecondary = ProfitLensPalette.Night,
    tertiary = ProfitLensPalette.Amber,
    background = ProfitLensPalette.Night,
    onBackground = ProfitLensPalette.TextPrimary,
    surface = ProfitLensPalette.NightElevated,
    onSurface = ProfitLensPalette.TextPrimary,
    surfaceVariant = ProfitLensPalette.NightRaised,
    onSurfaceVariant = ProfitLensPalette.TextSecondary,
    error = ProfitLensPalette.Rose,
    outline = ProfitLensPalette.Border
)

private val LightColors = lightColorScheme(
    primary = ProfitLensPalette.LightViolet,
    onPrimary = ProfitLensPalette.LightSurface,
    secondary = ProfitLensPalette.LightTeal,
    onSecondary = ProfitLensPalette.LightSurface,
    tertiary = ColorFallback.amber,
    background = ProfitLensPalette.LightBackground,
    onBackground = ProfitLensPalette.LightText,
    surface = ProfitLensPalette.LightSurface,
    onSurface = ProfitLensPalette.LightText,
    surfaceVariant = ProfitLensPalette.LightSurfaceRaised,
    onSurfaceVariant = ProfitLensPalette.LightMuted,
    error = ProfitLensPalette.LightRose,
    outline = ProfitLensPalette.LightBorder
)

@Composable
fun ProfitLensTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = ProfitLensTypography,
        content = content
    )
}

private object ColorFallback {
    val amber = androidx.compose.ui.graphics.Color(0xFF93600D)
}
