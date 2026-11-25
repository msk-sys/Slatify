package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val UniversalColorScheme = lightColorScheme(
    primary = SlatifyGreen,
    onPrimary = Color.White,
    primaryContainer = SlatifyGreenGlow,
    onPrimaryContainer = SlatifyGreen,
    secondary = UniversalSecondaryText,
    onSecondary = UniversalSurface,
    secondaryContainer = UniversalBorder,
    onSecondaryContainer = UniversalPrimaryText,
    background = UniversalBackground,
    onBackground = UniversalPrimaryText,
    surface = UniversalSurface,
    onSurface = UniversalPrimaryText,
    surfaceVariant = UniversalSurface,
    onSurfaceVariant = UniversalSecondaryText,
    outline = UniversalBorder,
    outlineVariant = UniversalBorder,
    errorContainer = UniversalSurface,
    onErrorContainer = WarningAmber,
)

@Composable
fun SlatifyTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = UniversalColorScheme,
        typography = SlatifyTypography,
        content = content,
    )
}
