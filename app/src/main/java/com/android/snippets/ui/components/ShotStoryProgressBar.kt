package com.android.snippets.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun ShotStoryProgressBar(
    progressProvider: () -> Float,
    wavePhaseProvider: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface
) {
    val wavePath = remember { Path() }
    Canvas(modifier = modifier) {
        val progress = progressProvider()
        val wavePhase = wavePhaseProvider()
        val width = size.width
        val height = size.height
        val centerY = height / 2f
        val cornerRadius = height / 2f

        val activeWidth = width * progress.coerceIn(0f, 1f)
        val remainingWidth = width - activeWidth

        if (remainingWidth > 0f) {
            drawRoundRect(
                color = color.copy(alpha = 0.35f),
                topLeft = Offset(activeWidth, 0f),
                size = Size(remainingWidth, height),
                cornerRadius = CornerRadius(cornerRadius, cornerRadius)
            )
        }

        // Active shot progress bar (M3 Expressive specs): 8dp height, 4dp stroke, 40dp wavelength, 3dp amplitude
        val maxAmplitude = 3.dp.toPx()
        val amplitude = when {
            progress <= 0.1f -> 0f
            progress <= 0.15f -> maxAmplitude * ((progress - 0.1f) / 0.05f)
            progress <= 0.6f -> maxAmplitude
            else -> maxAmplitude * (1f - (progress - 0.6f) / 0.4f)
        }

        if (amplitude > 0.1f) {
            wavePath.reset()
            val wavelengthPx = 40.dp.toPx()
            val numPoints = (activeWidth / 2.dp.toPx()).toInt().coerceIn(30, 300)
            for (step in 0..numPoints) {
                val x = (activeWidth * step) / numPoints
                val wave = sin((x / wavelengthPx) * 2 * PI + wavePhase).toFloat()
                val y = centerY + wave * amplitude
                if (step == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            }
            drawPath(
                path = wavePath,
                color = color,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
        } else if (activeWidth > 0f) {
            drawRoundRect(
                color = color,
                size = Size(activeWidth, height),
                cornerRadius = CornerRadius(cornerRadius, cornerRadius)
            )
        }

        val dotColor = if (progress >= 1f) color else color.copy(alpha = 0.6f)
        drawCircle(
            color = dotColor,
            radius = 2.dp.toPx(),
            center = Offset(width - 2.dp.toPx(), centerY)
        )
    }
}
