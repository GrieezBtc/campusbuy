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

private val LightColorScheme = lightColorScheme(
    primary = OxfordNavy,
    onPrimary = Color.White,
    primaryContainer = OxfordNavyContainer,
    onPrimaryContainer = OnOxfordNavyContainer,
    secondary = CampusCoral,
    onSecondary = Color.White,
    secondaryContainer = CampusCoralContainer,
    onSecondaryContainer = OnCampusCoralContainer,
    tertiary = VerifiedEmerald,
    onTertiary = Color.White,
    tertiaryContainer = VerifiedEmeraldContainer,
    onTertiaryContainer = OnVerifiedEmeraldContainer,
    background = WarmIvory,
    onBackground = SlateInk,
    surface = CreamSurfaceElevated,
    onSurface = SlateInk,
    surfaceVariant = CreamSurface,
    onSurfaceVariant = SlateMuted,
    outline = WarmOutline,
    outlineVariant = Color(0xFFE9E4D8),
    error = OutOfStockCrimson,
    onError = Color.White,
    errorContainer = OutOfStockContainer,
    onErrorContainer = OnOutOfStockContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = Color(0xFFD7E2F7),
    secondary = DarkSecondary,
    onSecondary = Color(0xFF4F1306),
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = Color(0xFFFFDBD2),
    tertiary = Color(0xFF6DD58C),
    onTertiary = Color(0xFF04381E),
    tertiaryContainer = Color(0xFF0A4D2A),
    onTertiaryContainer = Color(0xFFD4F5E2),
    background = DarkBackground,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkMuted,
    outline = DarkOutline,
    outlineVariant = Color(0xFF283244),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

val CampusBuyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CampusBuyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = CampusBuyTypography,
        shapes = CampusBuyShapes,
        content = content
    )
}
