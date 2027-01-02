@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.android.snippets.ui.theme

import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import com.ln.android.snippets.R
import java.io.File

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

val Typography = Typography(fontFamily = GoogleSans)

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

val RobotoFlexTypography = Typography(fontFamily = RobotoFlex)
val SystemTypography = Typography(fontFamily = FontFamily.Default)

fun loadCustomFontFamily(path: String): FontFamily? {
    if (path.isBlank()) return null
    val file = File(path)
    if (!file.exists() || !file.isFile || file.length() == 0L) return null
    return runCatching {
        FontFamily(Typeface.createFromFile(file))
    }.getOrNull()
}
