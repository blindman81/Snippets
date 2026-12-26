package com.android.snippets.ui.components

import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Standard 56x56 Material 3 Floating Action Button.
 * Stays persistent above scrolling content (does not hide on scroll).
 */
@Composable
fun SnippetsFAB(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = FloatingActionButtonDefaults.shape,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    hapticFeedback: HapticFeedbackType? = HapticFeedbackType.Confirm
) {
    val haptic = LocalHapticFeedback.current
    FloatingActionButton(
        onClick = {
            hapticFeedback?.let { haptic.performHapticFeedback(it) }
            onClick()
        },
        modifier = modifier,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription
        )
    }
}
