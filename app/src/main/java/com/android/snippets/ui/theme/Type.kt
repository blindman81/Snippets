@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.android.snippets.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.sp
import com.ln.android.snippets.R

/**
 * Creates a FontVariation setting for the Roundness (ROND) axis of Google Sans Flex.
 * @param value A float between 0f (sharp, formal geometric) and 100f (fully rounded, friendly).
 */
fun roundness(value: Float): FontVariation.Setting {
    require(value in 0f..100f) { "Roundness (ROND) value must be between 0f and 100f" }
    return FontVariation.Setting("ROND", value)
}

val baseVariation = FontVariation.Settings(roundness(100f))

val GoogleSans = FontFamily(
    Font(R.font.google_sans_flex, weight = FontWeight.Thin, variationSettings = baseVariation.merge(FontVariation.weight(100))),
    Font(R.font.google_sans_flex, weight = FontWeight.Light, variationSettings = baseVariation.merge(FontVariation.weight(300))),
    Font(R.font.google_sans_flex, weight = FontWeight.Normal, variationSettings = baseVariation.merge(FontVariation.weight(400))),
    Font(R.font.google_sans_flex, weight = FontWeight.Medium, variationSettings = baseVariation.merge(FontVariation.weight(500))),
    Font(R.font.google_sans_flex, weight = FontWeight.SemiBold, variationSettings = baseVariation.merge(FontVariation.weight(600))),
    Font(R.font.google_sans_flex, weight = FontWeight.Bold, variationSettings = baseVariation.merge(FontVariation.weight(700))),
    Font(R.font.google_sans_flex, weight = FontWeight.ExtraBold, variationSettings = baseVariation.merge(FontVariation.weight(800))),
    Font(R.font.google_sans_flex, weight = FontWeight.Black, variationSettings = baseVariation.merge(FontVariation.weight(900)))
)

val GoogleSansFlexRound = GoogleSans

private val BaseTypography = Typography(fontFamily = GoogleSans)

val Typography = Typography(
    fontFamily = GoogleSans,
    titleLarge = BaseTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = BaseTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = BaseTypography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = BaseTypography.labelLarge.copy(fontWeight = FontWeight.Bold),
    labelMedium = BaseTypography.labelMedium.copy(fontWeight = FontWeight.Bold),
    labelSmall = BaseTypography.labelSmall.copy(fontWeight = FontWeight.Bold)
)

val titleEmphasized = Typography.titleLarge.copy(
    fontFamily = GoogleSans,
    fontSize = 32.sp,
    lineHeight = 40.sp,
    fontWeight = FontWeight.SemiBold
)
