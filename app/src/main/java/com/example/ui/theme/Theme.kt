package com.example.ui.theme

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

private val WarmTealLightColorScheme = lightColorScheme(
    primary = TealPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = TealSoftLight,
    onPrimaryContainer = TealPressedLight,
    secondary = TealPressedLight,
    onSecondary = Color.White,
    secondaryContainer = WarmLightChip,
    onSecondaryContainer = WarmLightChipText,
    tertiary = WarmGoldLight,
    onTertiary = Color.White,
    background = WarmLightBg,
    onBackground = WarmLightText,
    surface = WarmLightSurface,
    onSurface = WarmLightText,
    surfaceVariant = WarmLightChip,
    onSurfaceVariant = WarmLightTextMuted,
    surfaceContainerLow = WarmLightSurface,
    surfaceContainer = WarmLightSurface,
    surfaceContainerHigh = WarmLightChip,
    outline = WarmLightBorder,
    outlineVariant = WarmLightBorder,
    error = BrickDangerLight,
    onError = Color.White
)

private val WarmTealDarkColorScheme = darkColorScheme(
    primary = TealPrimaryDark,
    onPrimary = Color(0xFF0A2421),
    primaryContainer = TealSoftDark,
    onPrimaryContainer = TealPrimaryDark,
    secondary = TealPressedDark,
    onSecondary = Color(0xFF08201D),
    secondaryContainer = WarmDarkChip,
    onSecondaryContainer = WarmDarkChipText,
    tertiary = WarmGoldDark,
    onTertiary = Color(0xFF281D06),
    background = WarmDarkBg,
    onBackground = WarmDarkText,
    surface = WarmDarkSurface,
    onSurface = WarmDarkText,
    surfaceVariant = WarmDarkChip,
    onSurfaceVariant = WarmDarkTextMuted,
    surfaceContainerLow = WarmDarkSurface,
    surfaceContainer = WarmDarkSurface,
    surfaceContainerHigh = WarmDarkChip,
    outline = WarmDarkBorder,
    outlineVariant = WarmDarkBorder,
    error = BrickDangerDark,
    onError = Color(0xFF2B0E0B)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun LinkYarTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) WarmTealDarkColorScheme else WarmTealLightColorScheme

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
