package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldLight,
    onPrimary = DeepPine,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldContainerLight,
    secondary = CompassGoldLight,
    onSecondary = Color(0xFF2B1A00),
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = GoldContainerLight,
    tertiary = AzureRouteLight,
    onTertiary = Color(0xFF001C3B),
    tertiaryContainer = AzureContainerDark,
    onTertiaryContainer = AzureContainerLight,
    background = ObsidianBg,
    onBackground = MistTextPrimary,
    surface = ObsidianSurface,
    onSurface = MistTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = MistTextSecondary,
    outline = SlateBorderDark,
    error = CoralErrorDark
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = DeepPine,
    secondary = CompassGold,
    onSecondary = Color.White,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = Color(0xFF3E2600),
    tertiary = AzureRoute,
    onTertiary = Color.White,
    tertiaryContainer = AzureContainerLight,
    onTertiaryContainer = Color(0xFF09254D),
    background = AlabasterBg,
    onBackground = SlateTextPrimary,
    surface = AlabasterSurface,
    onSurface = SlateTextPrimary,
    surfaceVariant = Color(0xFFEAF1EE),
    onSurfaceVariant = SlateTextSecondary,
    outline = SlateBorderLight,
    error = CoralErrorLight
)

val GeoMapShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun GeoMapTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = GeoMapTypography,
        shapes = GeoMapShapes,
        content = content
    )
}
