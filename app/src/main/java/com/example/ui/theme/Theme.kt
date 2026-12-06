package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val KeyCraftDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF041421),
    primaryContainer = Color(0xFF0E3454),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = LuminousIndigo,
    onSecondary = Color(0xFF110F36),
    secondaryContainer = Color(0xFF28245E),
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = MintSignal,
    onTertiary = Color(0xFF04261B),
    tertiaryContainer = Color(0xFF0C3B2D),
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = ObsidianBg,
    onBackground = InkPrimaryDark,
    surface = ObsidianSurface,
    onSurface = InkPrimaryDark,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = InkSecondaryDark,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2B3B5E),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1F2B47),
    error = CoralAlert,
    onError = Color(0xFF2E0808),
    errorContainer = Color(0xFF4C1418),
    onErrorContainer = Color(0xFFFECACA)
)

private val KeyCraftLightColorScheme = lightColorScheme(
    primary = DeepCyanLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = DeepIndigoLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF1E1B4B),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF064E3B),
    background = FrostBg,
    onBackground = InkPrimaryLight,
    surface = FrostSurface,
    onSurface = InkPrimaryLight,
    surfaceVariant = FrostSurfaceElevated,
    onSurfaceVariant = InkSecondaryLight,
    surfaceContainerLowest = FrostSurface,
    surfaceContainerLow = FrostBg,
    surfaceContainer = FrostSurfaceElevated,
    surfaceContainerHigh = FrostSurfaceHigh,
    surfaceContainerHighest = Color(0xFFD1DDF0),
    outline = FrostBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val KeyCraftShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KeyCraftTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) KeyCraftDarkColorScheme else KeyCraftLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = KeyCraftShapes,
        content = content
    )
}
