package com.minishop.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MiniShopLightColorScheme = lightColorScheme(
    primary = SkyPrimary,
    onPrimary = Color.White,
    primaryContainer = SkyPrimaryContainer,
    onPrimaryContainer = SkyOnPrimaryContainer,
    secondary = SkySecondary,
    onSecondary = Color.White,
    secondaryContainer = SkySecondaryContainer,
    onSecondaryContainer = SkyOnSecondaryContainer,
    tertiary = PromoRed,
    onTertiary = Color.White,
    tertiaryContainer = PromoRedContainer,
    onTertiaryContainer = Color(0xFF881337),
    background = SkyBackground,
    onBackground = SlateInk,
    surface = SkySurface,
    onSurface = SlateInk,
    surfaceVariant = SkySurfaceVariant,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = SkyBackground,
    surfaceContainer = SkySurfaceVariant,
    surfaceContainerHigh = SkySurfaceContainer,
    outline = SkyOutline,
    outlineVariant = SkyOutlineVariant,
    error = PromoRed,
    onError = Color.White,
    errorContainer = PromoRedContainer,
    onErrorContainer = Color(0xFF881337),
)

private val MiniShopShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MiniShopTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MiniShopLightColorScheme,
        typography = MiniShopTypography,
        shapes = MiniShopShapes,
        content = content
    )
}
