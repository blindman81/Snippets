package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.ln.android.snippets.R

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
                text = "Rename box",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = LocalAppFontFamily.current,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                fontFamily = LocalAppFontFamily.current
            )
        },
        text = {
            val focusRequester = remember { FocusRequester() }
            val keyboardController = LocalSoftwareKeyboardController.current

            CharacterLimitedTextField(
                state = textState,
                label = "Box name",
                maxLength = 15,
                leadingIcon = {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_box),
                        contentDescription = null
                    )
                },
                trailingIcon = if (textState.text.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                textState.clearText()
                                focusRequester.requestFocus()
                                keyboardController?.show()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cancel,
                                contentDescription = "Clear box name"
                            )
                        }
                    }
                } else {
                    null
                },
                onSubmit = submitName,
                modifier = Modifier.focusRequester(focusRequester)
            )
        }
    )
}
