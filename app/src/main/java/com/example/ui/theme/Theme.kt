package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val XoxoColorScheme = darkColorScheme(
    primary = XoxoOrange,
    onPrimary = ObsidianBg,
    primaryContainer = XoxoOrangeDark,
    onPrimaryContainer = TextPrimary,
    secondary = XoxoCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = XoxoCyanDark,
    onSecondaryContainer = TextPrimary,
    tertiary = XoxoGold,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonCard,
    onSurfaceVariant = TextSecondary,
    outline = CarbonStroke,
    outlineVariant = CarbonCardElevated
)

private val XoxoShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

@Composable
fun XoxoDriftTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = XoxoColorScheme,
        typography = XoxoTypography,
        shapes = XoxoShapes,
        content = content
    )
}
