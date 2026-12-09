package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.theme.LocalAppFontFamily

@Composable
fun DeleteConfirmationDialog(
    count: Int = 1,
    hasPublicPhotos: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var unpublish by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onConfirm(unpublish)
                }
            ) {
                Text("Delete", fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    onDismiss()
                }
            ) {
                Text("Cancel", fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
            }
        },
        title = {
            Text(
                text = if (count > 1) "Delete $count photos?" else "Delete photo?",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = LocalAppFontFamily.current,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                fontFamily = LocalAppFontFamily.current
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (count > 1) "Snippets written for these photos will also be deleted." else "Snippets written for this photo will also be deleted.",
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = LocalAppFontFamily.current),
                    fontFamily = LocalAppFontFamily.current,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasPublicPhotos) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Checkbox(
                            checked = unpublish,
                            onCheckedChange = { unpublish = it },
                            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Also remove from public community feed",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = LocalAppFontFamily.current),
                            fontFamily = LocalAppFontFamily.current,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    )
}
