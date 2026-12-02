package com.android.snippets.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.color.MaterialColors

// ── Material You Monet Snippet Styling ──────────────────────────────────────
// Snippets dynamically adopt Monet dynamic colors from MaterialTheme (secondaryContainer / onSecondaryContainer)

@Composable
fun rememberSnippetBackgroundColor(): Color {
    return MaterialTheme.colorScheme.secondaryContainer
}

@Composable
fun rememberSnippetTextColor(): Color {
    return MaterialTheme.colorScheme.onSecondaryContainer
}

fun getSnippetBackgroundColorInt(context: android.content.Context, isDark: Boolean = false): Int {
    return getAppColorScheme(context, isDark).secondaryContainer.toArgb()
}

fun getSnippetTextColorInt(context: android.content.Context, isDark: Boolean = false): Int {
    return getAppColorScheme(context, isDark).onSecondaryContainer.toArgb()
}

// ── Material 3 Expressive Category Glyph Colors ─────────────────────────────
// Seed colors derived from AOSP Settings homepage icon categories and resolved
// into accessible pastel tonal container / on-container pairs via MaterialColors.

object ExpressiveGlyphSeeds {
    val SkyBlue = Color(0xFF00B8EA)
    val Blue = Color(0xFF2196F3)
    val CobaltBlue = Color(0xFF1A73E8)
    val PinkRose = Color(0xFFF15B8D)
    val EmeraldGreen = Color(0xFF739380)
    val Purple = Color(0xFF8A4CE6)
    val Orange = Color(0xFFFF7E0F)
    val Yellow = Color(0xFFFDD835)
    val Red = Color(0xFFD93025)
    val Gray = Color(0xFF9E9E9E)
}

@Immutable
data class GlyphColors(
    val container: Color,
    val glyph: Color
)

/**
 * Resolves a [seedColor] into a pastel container and high-contrast glyph color pair
 * using Material 3 color roles, optionally harmonized with the active dynamic primary color.
 */
@Composable
fun rememberPastelGlyphColors(
    seedColor: Color,
    harmonizeWithPrimary: Boolean = seedColor != ExpressiveGlyphSeeds.Gray &&
        seedColor != ExpressiveGlyphSeeds.Yellow &&
        seedColor != ExpressiveGlyphSeeds.Red &&
        seedColor != ExpressiveGlyphSeeds.SkyBlue &&
        seedColor != ExpressiveGlyphSeeds.Purple
): GlyphColors {
    val isDarkTheme = LocalIsDarkTheme.current
    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()

    return remember(seedColor, primaryArgb, harmonizeWithPrimary, isDarkTheme) {
        val targetArgb = if (harmonizeWithPrimary) {
            MaterialColors.harmonize(seedColor.toArgb(), primaryArgb)
        } else {
            seedColor.toArgb()
        }
        val lightRoles = MaterialColors.getColorRoles(targetArgb, true)
        val darkRoles = MaterialColors.getColorRoles(targetArgb, false)

        // Pixel Settings uses Tone 90 containers in light mode and slightly deeper Tone 80
        // pastel containers in dark mode, with Tone 30 colored glyphs in both modes.
        GlyphColors(
            container = Color(if (isDarkTheme) darkRoles.accent else lightRoles.accentContainer),
            glyph = Color(darkRoles.accentContainer)
        )
    }
}