package com.android.snippets.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle

private val SnippetPlatformTextStyle = PlatformTextStyle(includeFontPadding = false)
private val SnippetLineHeightStyle = LineHeightStyle.Default.copy(mode = LineHeightStyle.Mode.PerLine)

@Composable
fun getSnippetTextStyle(
    base: TextStyle
): TextStyle {
    val fontFamily = LocalAppFontFamily.current
    return remember(base, fontFamily) {
        base.copy(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            platformStyle = SnippetPlatformTextStyle,
            lineHeightStyle = SnippetLineHeightStyle
        )
    }
}
