package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldPrimaryContainer,
    onPrimaryContainer = EmeraldOnPrimaryContainer,
    secondary = AmberSecondary,
    onSecondary = AmberOnSecondary,
    secondaryContainer = AmberSecondaryContainer,
    onSecondaryContainer = AmberOnSecondaryContainer,
    tertiary = SlateTertiary,
    onTertiary = SlateOnTertiary,
    tertiaryContainer = SlateTertiaryContainer,
    onTertiaryContainer = SlateOnTertiaryContainer,
    background = PaperBackground,
    onBackground = InkPrimary,
    surface = LedgerSurface,
    onSurface = InkPrimary,
    surfaceVariant = LedgerSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLow = LedgerSurfaceContainerLow,
    surfaceContainer = LedgerSurface,
    surfaceContainerHigh = LedgerSurfaceContainerHigh,
    outline = LedgerOutline,
    outlineVariant = LedgerOutlineVariant,
    error = ErrorRed,
    errorContainer = ErrorRedContainer,
    onErrorContainer = OnErrorRedContainer,
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldDarkPrimary,
    onPrimary = EmeraldDarkOnPrimary,
    primaryContainer = EmeraldDarkPrimaryContainer,
    onPrimaryContainer = EmeraldDarkOnPrimaryContainer,
    secondary = AmberDarkSecondary,
    onSecondary = AmberDarkOnSecondary,
    secondaryContainer = AmberDarkSecondaryContainer,
    onSecondaryContainer = AmberDarkOnSecondaryContainer,
    tertiary = SlateDarkTertiary,
    onTertiary = SlateDarkOnTertiary,
    tertiaryContainer = SlateDarkTertiaryContainer,
    onTertiaryContainer = SlateDarkOnTertiaryContainer,
    background = ObsidianBackground,
    onBackground = ObsidianInkPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianInkPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianInkSecondary,
    surfaceContainerLow = ObsidianSurfaceContainerLow,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
)

data class BandColors(
    val low: Color,
    val lowContainer: Color,
    val mid: Color,
    val midContainer: Color,
    val high: Color,
    val highContainer: Color,
)

private val LightBandColors = BandColors(
    low = BandLow,
    lowContainer = BandLowContainer,
    mid = BandMid,
    midContainer = BandMidContainer,
    high = BandHigh,
    highContainer = BandHighContainer,
)

private val DarkBandColors = BandColors(
    low = BandLowDark,
    lowContainer = BandLowDarkContainer,
    mid = BandMidDark,
    midContainer = BandMidDarkContainer,
    high = BandHighDark,
    highContainer = BandHighDarkContainer,
)

val LocalBandColors = staticCompositionLocalOf { LightBandColors }

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun StudentAssessmentTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isAmharic: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val bandColors = if (darkTheme) DarkBandColors else LightBandColors
    val typography = buildAppTypography(isAmharic = isAmharic)

    CompositionLocalProvider(LocalBandColors provides bandColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = AppShapes,
            content = content,
        )
    }
}

object AssessmentThemeExtras {
    val bands: BandColors
        @Composable
        @ReadOnlyComposable
        get() = LocalBandColors.current
}
