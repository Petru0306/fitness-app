package com.odyssey.fitnessapp.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.odyssey.fitnessapp.ui.platform.systemReducedMotion
import androidx.compose.ui.graphics.Color

/**
 * One theme, dark: the app is used under gym lights and at night, and its look is the night sea.
 * Material's roles are filled from [Palette], so stock components already follow the design;
 * the app's own components live in ui/components.
 */
private val Scheme = darkColorScheme(
    primary = Palette.Bronze,
    onPrimary = Palette.BronzeInk,
    primaryContainer = Palette.BronzeShadow,
    onPrimaryContainer = Palette.BronzeLight,
    inversePrimary = Palette.BronzeDeep,
    secondary = Palette.Aegean,
    onSecondary = Palette.Abyss,
    secondaryContainer = Palette.AegeanShadow,
    onSecondaryContainer = Palette.AegeanPale,
    tertiary = Palette.Ochre,
    onTertiary = Palette.Abyss,
    tertiaryContainer = Palette.OchreShadow,
    onTertiaryContainer = Palette.Ochre,
    error = Palette.Blood,
    onError = Palette.Abyss,
    errorContainer = Palette.BloodShadow,
    onErrorContainer = Palette.Blood,
    background = Palette.Abyss,
    onBackground = Palette.Marble,
    surface = Palette.Abyss,
    onSurface = Palette.Marble,
    surfaceVariant = Palette.Plank,
    onSurfaceVariant = Palette.Mist,
    surfaceTint = Color.Transparent,
    surfaceBright = Palette.Rope,
    surfaceDim = Palette.Abyss,
    surfaceContainerLowest = Palette.Abyss,
    surfaceContainerLow = Palette.Deep,
    surfaceContainer = Palette.Hull,
    surfaceContainerHigh = Palette.HullHigh,
    surfaceContainerHighest = Palette.Plank,
    inverseSurface = Palette.Marble,
    inverseOnSurface = Palette.Abyss,
    outline = Palette.Stone,
    outlineVariant = Palette.Rope,
    scrim = Color.Black,
)

private val OdysseyShapes = Shapes(
    extraSmall = RoundedCornerShape(Radius.sm),
    small = RoundedCornerShape(Radius.sm),
    medium = RoundedCornerShape(Radius.lg),
    large = RoundedCornerShape(Radius.lg),
    extraLarge = RoundedCornerShape(Radius.xl),
)

@Composable
fun FitnessTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalReducedMotion provides systemReducedMotion()) {
        MaterialTheme(
            colorScheme = Scheme,
            typography = odysseyTypography(),
            shapes = OdysseyShapes,
            content = content,
        )
    }
}
