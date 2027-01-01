@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.theme.LocalAppFontFamily

@Composable
fun DeleteConfirmationDialog(
    count: Int = 1,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onConfirm()
                }
            ) {
                Text("Delete", fontFamily = LocalAppFontFamily.current)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    onDismiss()
                }
            ) {
                Text("Cancel", fontFamily = LocalAppFontFamily.current)
            }
        },
        title = {
            Text(
                text = if (count > 1) "Delete $count photos?" else "Delete photo?",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = LocalAppFontFamily.current,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                fontFamily = LocalAppFontFamily.current
            )
        },
        text = {
            Text(
                text = if (count > 1) "Snippets written for these photos will also be deleted." else "Snippets written for this photo will also be deleted.",
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = LocalAppFontFamily.current),
                fontFamily = LocalAppFontFamily.current,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    )
}
