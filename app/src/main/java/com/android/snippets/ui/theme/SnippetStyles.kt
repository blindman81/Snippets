package com.android.snippets.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle

@Composable
fun getSnippetTextStyle(
    base: TextStyle
): TextStyle {
    return base.copy(
        fontFamily = LocalAppFontFamily.current,
        fontWeight = FontWeight.SemiBold,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle.Default.copy(mode = LineHeightStyle.Mode.PerLine)
    )
}
