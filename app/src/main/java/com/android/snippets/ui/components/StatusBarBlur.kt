package com.android.snippets.ui.components

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.blur.BlurStop
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Applies a progressive vertical blur along the status bar region at the top of a
 * composable on Android 13 (API 33) and higher so scrolling content softens smoothly
 * behind the status bar. On older Android versions this is a no-op.
 *
 * When used with `verticalScroll`, apply this modifier **before** `verticalScroll` so
 * the blur stays anchored to the top of the viewport rather than scrolling with content.
 */
fun Modifier.statusBarBlur(
    statusBarTop: Dp,
    maxRadius: Dp = 16.dp,
    transitionHeight: Dp = 16.dp
): Modifier {
    if (
        statusBarTop <= 0.dp ||
        maxRadius <= 0.dp ||
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
    ) {
        return this
    }
    val blurEnd = statusBarTop + transitionHeight
    return this.blur {
        val height = size.height
        if (height > 0.dp) {
            val endFraction = (blurEnd / height).coerceIn(0.01f, 1f)
            val midFraction = (endFraction * 0.55f).coerceIn(0f, endFraction)
            blurRadiusSpec = BlurRadiusSpec.verticalGradient(
                stops = listOf(
                    BlurStop(fraction = 0f, radius = maxRadius),
                    BlurStop(fraction = midFraction, radius = maxRadius * 0.35f),
                    BlurStop(fraction = endFraction, radius = 0.dp)
                )
            )
            edgeTreatment = BlurredEdgeTreatment.Rectangle
        }
    }
}
