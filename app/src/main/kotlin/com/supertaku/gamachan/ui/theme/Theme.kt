package com.supertaku.gamachan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Every slot is set on purpose: any left out falls back to Material's purple.
// Cards, menus and dialogs are "surfaceContainer", the line between things "outlineVariant".
private val LightColors = lightColorScheme(
    primary = Pine,
    onPrimary = Color.White,
    primaryContainer = Tint,
    onPrimaryContainer = Ink,
    inversePrimary = SnackMint,
    secondary = Pine,
    onSecondary = Color.White,
    secondaryContainer = Tint,
    onSecondaryContainer = Ink,
    tertiary = SoftInk,
    onTertiary = Color.White,
    tertiaryContainer = Line,
    onTertiaryContainer = Ink,
    background = Page,
    onBackground = Ink,
    surface = Page,
    onSurface = Ink,
    surfaceVariant = Line,
    onSurfaceVariant = SoftInk,
    surfaceTint = Pine,
    inverseSurface = Ink,
    inverseOnSurface = Color.White,
    surfaceBright = Color.White,
    surfaceDim = Line,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Line,
    outline = Color(0xFF74827A),
    outlineVariant = Line,
    error = Brick,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD4),
    onErrorContainer = Color(0xFF410802),
)

private val DarkColors = darkColorScheme(
    primary = Mint,
    onPrimary = DeepPine,
    primaryContainer = NightTint,
    onPrimaryContainer = NightInk,
    inversePrimary = SnackMint,
    secondary = Mint,
    onSecondary = DeepPine,
    secondaryContainer = NightTint,
    onSecondaryContainer = NightInk,
    tertiary = NightSoftInk,
    onTertiary = NightPage,
    tertiaryContainer = NightLine,
    onTertiaryContainer = NightInk,
    background = NightPage,
    onBackground = NightInk,
    surface = NightPage,
    onSurface = NightInk,
    surfaceVariant = NightLine,
    onSurfaceVariant = NightSoftInk,
    surfaceTint = Mint,
    // Lighter than the cards, so that the "Saved" line stands out from them.
    inverseSurface = NightSnack,
    inverseOnSurface = Color.White,
    surfaceBright = NightLine,
    surfaceDim = NightPage,
    surfaceContainerLowest = NightCard,
    surfaceContainerLow = NightCard,
    surfaceContainer = NightCard,
    surfaceContainerHigh = NightCard,
    surfaceContainerHighest = NightLine,
    outline = Color(0xFF7F9087),
    outlineVariant = NightLine,
    error = NightBrick,
    onError = Color(0xFF5F150B),
    errorContainer = Color(0xFF802A1D),
    onErrorContainer = Color(0xFFFFDAD4),
)

private val GamachanShapes = Shapes(
    extraSmall = RoundedCornerShape(16.dp), // text fields and menus
    small = RoundedCornerShape(18.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(26.dp), // cards
    extraLarge = RoundedCornerShape(30.dp), // dialogs
)

/** Follows the phone's light or dark setting. No wallpaper-based colours: the app stays green. */
@Composable
fun GamachanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalLook provides if (darkTheme) DarkLook else LightLook,
        LocalMotion provides motionIsOn(),
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            shapes = GamachanShapes,
            typography = GamachanTypography,
            content = content,
        )
    }
}
