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

private val EmeraldGoldDarkColorScheme = darkColorScheme(
    primary = EmeraldBright,
    onPrimary = OnEmeraldPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = RoyalGold,
    onSecondary = OnRoyalGold,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = ChampagneGlow,
    tertiary = ChampagneGlow,
    background = ForestObsidianBg,
    onBackground = TextPrimaryDark,
    surface = EmeraldSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = EmeraldSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLow = EmeraldSurface,
    surfaceContainer = EmeraldSurfaceElevated,
    surfaceContainerHigh = EmeraldSurfaceHigh,
    outline = EmeraldOutline,
    error = RoseError
)

private val EmeraldGoldLightColorScheme = lightColorScheme(
    primary = DeepEmerald,
    onPrimary = Color.White,
    primaryContainer = DeepEmeraldContainer,
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = DeepGold,
    onSecondary = Color.White,
    secondaryContainer = DeepGoldContainer,
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = BurnishedGold,
    background = IvoryBg,
    onBackground = TextPrimaryLight,
    surface = IvorySurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = IvorySurfaceElevated,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLow = IvorySurface,
    surfaceContainer = IvorySurfaceElevated,
    surfaceContainerHigh = Color(0xFFD8E8DF),
    outline = IvoryOutline,
    error = Color(0xFFDC2626)
)

private val LinkYarShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LinkYarTheme(
    darkTheme: Boolean = true,
    useSystemTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = if (useSystemTheme) isSystemInDarkTheme() else darkTheme
    val colorScheme = if (isDark) EmeraldGoldDarkColorScheme else EmeraldGoldLightColorScheme

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = LinkYarShapes,
            content = content
        )
    }
}
