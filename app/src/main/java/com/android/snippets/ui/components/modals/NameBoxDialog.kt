package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import com.android.snippets.ui.theme.LocalAppFontFamily

/**
 * Dialog for naming or renaming a Box with the 15-character limit input style of [AddSnippetsDialog].
 */
@Composable
fun NameBoxDialog(
    initialName: String?,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val textState = rememberTextFieldState(initialName.orEmpty())

    val submitName = {
        val trimmed = textState.text.toString().trim()
        if (trimmed.isNotBlank() || !initialName.isNullOrBlank()) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onSave(trimmed.takeIf { it.isNotBlank() })
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = submitName,
                enabled = textState.text.isNotBlank() || !initialName.isNullOrBlank()
            ) {
                Text("Save", fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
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
                text = "Name Box",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = LocalAppFontFamily.current,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                fontFamily = LocalAppFontFamily.current
            )
        },
        text = {
            CharacterLimitedOutlinedTextField(
                state = textState,
                label = "Box name",
                maxLength = 15,
                onSubmit = submitName
            )
        }
    )
}
