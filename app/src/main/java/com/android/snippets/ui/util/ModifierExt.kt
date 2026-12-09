package com.android.snippets.ui.util

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Indication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Combines click and optional long-click handling with standard confirm / long-press haptics.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.hapticCombinedClickable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    indication: Indication? = ripple(color = MaterialTheme.colorScheme.primary)
): Modifier {
    val haptic = LocalHapticFeedback.current
    return combinedClickable(
        interactionSource = interactionSource,
        indication = indication,
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        },
        onLongClick = onLongClick?.let { longClick ->
            {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                longClick()
            }
        }
    )
}

/**
 * A modifier that reports the true bounding box of a rotated element to its parent layout (like FlowRow),
 * preventing rotated items from visually overlapping with adjacent items.
 */
fun Modifier.rotateWithBounds(degrees: Float): Modifier {
    if (degrees == 0f) return this
    return layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        
        val rad = Math.toRadians(degrees.toDouble())
        val absCos = Math.abs(Math.cos(rad)).toFloat()
        val absSin = Math.abs(Math.sin(rad)).toFloat()
        
        val boundingW = (placeable.width * absCos + placeable.height * absSin).toInt()
        val boundingH = (placeable.height * absCos + placeable.width * absSin).toInt()
        
        layout(boundingW, boundingH) {
            val x = (boundingW - placeable.width) / 2
            val y = (boundingH - placeable.height) / 2
            placeable.placeRelative(x, y)
        }
    }.graphicsLayer { rotationZ = degrees }
}

