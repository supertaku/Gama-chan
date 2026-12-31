package com.supertaku.gamachan.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R

// One font file holds every weight. It has no peso sign: Android draws that one from the phone's own font.
private fun figtree(weight: FontWeight) = Font(
    resId = R.font.figtree,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

/** The font of the whole app. Its licence is in assets/licenses. */
internal val AppFont = FontFamily(
    figtree(FontWeight.Medium),
    figtree(FontWeight.SemiBold),
    figtree(FontWeight.Bold),
    figtree(FontWeight.ExtraBold),
)

// "tnum" gives every digit the same width, so amounts line up and do not shake while they count.
private fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
    fontFamily = AppFont,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp,
    fontFeatureSettings = "tnum",
)

// SPEC.md section 5: text is at least 12sp.
internal val GamachanTypography = Typography(
    displayLarge = style(62, 70, FontWeight.Bold, -2.0),
    displayMedium = style(52, 58, FontWeight.Bold, -1.6),
    displaySmall = style(46, 51, FontWeight.Bold, -1.4),
    headlineLarge = style(34, 40, FontWeight.Bold, -0.8),
    headlineMedium = style(30, 36, FontWeight.Bold, -0.6),
    headlineSmall = style(26, 32, FontWeight.Bold, -0.5),
    titleLarge = style(21, 27, FontWeight.Bold, -0.4),
    titleMedium = style(18, 24, FontWeight.Bold, -0.2),
    titleSmall = style(15, 21, FontWeight.SemiBold),
    bodyLarge = style(16, 23, FontWeight.Medium),
    bodyMedium = style(15, 21, FontWeight.Medium),
    bodySmall = style(14, 19, FontWeight.Medium),
    labelLarge = style(16, 21, FontWeight.Bold),
    labelMedium = style(13, 17, FontWeight.SemiBold),
    labelSmall = style(12, 16, FontWeight.SemiBold),
)
