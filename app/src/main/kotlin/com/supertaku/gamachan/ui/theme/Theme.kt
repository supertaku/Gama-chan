package com.supertaku.gamachan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Every slot is set on purpose: any left out falls back to Material's purple.
private val LightColors = lightColorScheme(
    primary = Pine,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBDC),
    onPrimaryContainer = Color(0xFF00281B),
    inversePrimary = Mint,
    secondary = FrogGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3EAD9),
    onSecondaryContainer = Color(0xFF0A2914),
    tertiary = Color(0xFF4F625A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD9E2DE),
    onTertiaryContainer = Color(0xFF111F19),
    background = Paper,
    onBackground = Color(0xFF17201C),
    surface = Paper,
    onSurface = Color(0xFF17201C),
    surfaceVariant = Color(0xFFE1E8E3),
    onSurfaceVariant = Color(0xFF45514B),
    surfaceTint = Pine,
    inverseSurface = Color(0xFF2B322E),
    inverseOnSurface = Color(0xFFEDF2EE),
    surfaceBright = Paper,
    surfaceDim = Color(0xFFD7DCD8),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEDF1ED),
    surfaceContainerHigh = Color(0xFFE7ECE8),
    surfaceContainerHighest = Color(0xFFE1E7E2),
    outline = Color(0xFF75827B),
    outlineVariant = Color(0xFFC3CDC7),
    error = Brick,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD4),
    onErrorContainer = Color(0xFF410802),
)

private val DarkColors = darkColorScheme(
    primary = Mint,
    onPrimary = Color(0xFF00382A),
    primaryContainer = Pine,
    onPrimaryContainer = Color(0xFFCDEBDC),
    inversePrimary = Pine,
    secondary = Color(0xFF8FD3A0),
    onSecondary = Color(0xFF00391A),
    secondaryContainer = Color(0xFF1F4D33),
    onSecondaryContainer = Color(0xFFD3EAD9),
    tertiary = Color(0xFFB5CAC0),
    onTertiary = Color(0xFF21352C),
    tertiaryContainer = Color(0xFF374B42),
    onTertiaryContainer = Color(0xFFD9E2DE),
    background = Night,
    onBackground = Color(0xFFE0E6E1),
    surface = Night,
    onSurface = Color(0xFFE0E6E1),
    surfaceVariant = Color(0xFF3F4944),
    onSurfaceVariant = Color(0xFFBEC9C2),
    surfaceTint = Mint,
    inverseSurface = Color(0xFFE0E6E1),
    inverseOnSurface = Color(0xFF2B322E),
    surfaceBright = Color(0xFF343B37),
    surfaceDim = Night,
    surfaceContainerLowest = Color(0xFF09100D),
    surfaceContainerLow = Color(0xFF151D19),
    surfaceContainer = Color(0xFF19211D),
    surfaceContainerHigh = Color(0xFF232B27),
    surfaceContainerHighest = Color(0xFF2E3632),
    outline = Color(0xFF89938D),
    outlineVariant = Color(0xFF3F4944),
    error = Color(0xFFFFB4A6),
    onError = Color(0xFF5F150B),
    errorContainer = Color(0xFF802A1D),
    onErrorContainer = Color(0xFFFFDAD4),
)

/** Follows the phone's light or dark setting. No wallpaper-based colours: the app stays green. */
@Composable
fun GamachanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = GamachanTypography,
        content = content,
    )
}
