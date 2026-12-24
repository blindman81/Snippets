@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.android.snippets.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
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

val GoogleSansAppBar = FontFamily(
    Font(
        R.font.google_sans_flex,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            roundness(100f),
            FontVariation.weight(500),
            FontVariation.width(150f)
        )
    ),
    Font(
        R.font.google_sans_flex,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            roundness(100f),
            FontVariation.weight(600),
            FontVariation.width(150f)
        )
    ),
    Font(
        R.font.google_sans_flex,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            roundness(100f),
            FontVariation.weight(700),
            FontVariation.width(150f)
        )
    ),
    Font(
        R.font.google_sans_flex,
        weight = FontWeight.Black,
        variationSettings = FontVariation.Settings(
            roundness(100f),
            FontVariation.weight(900),
            FontVariation.width(150f)
        )
    )
)

val GoogleSansNoSnippets = FontFamily(
    Font(
        R.font.google_sans_flex,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            roundness(100f),
            FontVariation.weight(500),
            FontVariation.width(100f),
            FontVariation.slant(0f)
        )
    ),
    Font(
        R.font.google_sans_flex,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            roundness(100f),
            FontVariation.weight(600),
            FontVariation.width(100f),
            FontVariation.slant(0f)
        )
    )
)

private fun buildTypography(fontFamily: FontFamily): Typography {
    val base = Typography(fontFamily = fontFamily)
    return Typography(
        fontFamily = fontFamily,
        displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Normal),
        displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Normal),
        displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Normal),
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Normal),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Normal),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Normal),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Medium),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.Medium),
        bodyLarge = base.bodyLarge.copy(fontWeight = FontWeight.Normal),
        bodyMedium = base.bodyMedium.copy(fontWeight = FontWeight.Normal),
        bodySmall = base.bodySmall.copy(fontWeight = FontWeight.Normal),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Bold),
        labelMedium = base.labelMedium.copy(fontWeight = FontWeight.Bold),
        labelSmall = base.labelSmall.copy(fontWeight = FontWeight.Bold)
    )
}

val Typography = buildTypography(GoogleSans)

val RobotoFlex = FontFamily(
    Font(R.font.roboto_flex, weight = FontWeight.Thin, variationSettings = FontVariation.Settings(FontVariation.weight(100))),
    Font(R.font.roboto_flex, weight = FontWeight.Light, variationSettings = FontVariation.Settings(FontVariation.weight(300))),
    Font(R.font.roboto_flex, weight = FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.roboto_flex, weight = FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.roboto_flex, weight = FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.roboto_flex, weight = FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.roboto_flex, weight = FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
    Font(R.font.roboto_flex, weight = FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900)))
)

val RobotoFlexAppBar = FontFamily(
    Font(
        R.font.roboto_flex,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(500),
            FontVariation.width(150f)
        )
    ),
    Font(
        R.font.roboto_flex,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(600),
            FontVariation.width(150f)
        )
    ),
    Font(
        R.font.roboto_flex,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
            FontVariation.width(150f)
        )
    ),
    Font(
        R.font.roboto_flex,
        weight = FontWeight.Black,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(900),
            FontVariation.width(150f)
        )
    )
)

val RobotoFlexTypography = buildTypography(RobotoFlex)
val SystemTypography = buildTypography(FontFamily.Default)
