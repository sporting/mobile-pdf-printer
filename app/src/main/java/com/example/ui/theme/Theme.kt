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
    primary = VermilionPress,
    onPrimary = Color.White,
    primaryContainer = VermilionContainerLight,
    onPrimaryContainer = Color(0xFF410E06),
    secondary = InkSlate,
    onSecondary = Color.White,
    secondaryContainer = InkSlateContainerLight,
    onSecondaryContainer = InkSlate,
    tertiary = EmeraldSeal,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldContainerLight,
    onTertiaryContainer = Color(0xFF0A3A1B),
    background = PaperWarmBg,
    onBackground = OnPaperPrimary,
    surface = PaperWarmBg,
    onSurface = OnPaperPrimary,
    surfaceVariant = PaperElevated,
    onSurfaceVariant = OnPaperSecondary,
    surfaceContainerLowest = PaperSheetWhite,
    surfaceContainerLow = Color(0xFFFCFBF8),
    surfaceContainer = PaperElevated,
    surfaceContainerHigh = Color(0xFFE7E1D6),
    surfaceContainerHighest = Color(0xFFDFD8CB),
    outline = PaperOutline,
    outlineVariant = PaperOutlineSubtle,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF410002)
)

private val DarkColorScheme = darkColorScheme(
    primary = VermilionPressDark,
    onPrimary = Color(0xFF5D1308),
    primaryContainer = VermilionContainerDark,
    onPrimaryContainer = Color(0xFFFFDAD4),
    secondary = Color(0xFFB7C4D6),
    onSecondary = Color(0xFF1F2A38),
    secondaryContainer = InkSlateContainerDark,
    onSecondaryContainer = Color(0xFFD6E0EE),
    tertiary = EmeraldSealDark,
    onTertiary = Color(0xFF003917),
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = Color(0xFFBBF7D0),
    background = ObsidianInkBg,
    onBackground = OnObsidianPrimary,
    surface = ObsidianInkBg,
    onSurface = OnObsidianPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = OnObsidianSecondary,
    surfaceContainerLowest = Color(0xFF16191E),
    surfaceContainerLow = ObsidianSheet,
    surfaceContainer = ObsidianElevated,
    surfaceContainerHigh = Color(0xFF2B313B),
    surfaceContainerHighest = Color(0xFF343B47),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = ErrorDark,
    onError = Color(0xFF690005),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD6)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PdfPrinterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
