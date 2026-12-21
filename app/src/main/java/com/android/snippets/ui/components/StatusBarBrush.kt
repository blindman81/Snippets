package com.android.snippets.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Renders a vertical gradient brush over the status bar region so scrolling content
 * fades smoothly behind the status bar without introducing a color tint.
 */
@Composable
fun StatusBarBrush(
    statusBarTop: Dp,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer
) {
    if (statusBarTop <= 0.dp || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(statusBarTop)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        color,
                        color.copy(alpha = 0f)
                    )
                )
            )
    )
}
