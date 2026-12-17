package com.android.snippets.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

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