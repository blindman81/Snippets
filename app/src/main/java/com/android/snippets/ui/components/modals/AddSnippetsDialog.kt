package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.android.snippets.model.Photo
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.viewmodel.SnippetsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSnippetsDialog(
    photo: Photo,
    onAdd: (String) -> Unit,
    onClose: () -> Unit,
    viewModel: SnippetsViewModel
) {
    val haptic = LocalHapticFeedback.current
    val textState = rememberTextFieldState()

    val currentText = textState.text.toString()
    val filteredSuggestions = remember(currentText, viewModel.allUniqueSnippets, photo.snippets) {
        val existing = photo.snippets.toSet()
        val query = currentText.trim()
        if (query.isBlank()) {
            viewModel.allUniqueSnippets.filter { it !in existing }
        } else {
            viewModel.allUniqueSnippets.filter {
                it !in existing && it.contains(query, ignoreCase = true)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = textState.text.toString().trim()
                    if (trimmed.isNotBlank()) {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onAdd(trimmed)
                        onClose()
                    }
                },
                enabled = textState.text.isNotBlank()
            ) {
                Text("Add", fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    onClose()
                }
            ) {
                Text("Cancel", fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
            }
        },
        title = {
            Text(
                text = "Add a Snippet",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = LocalAppFontFamily.current,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                fontFamily = LocalAppFontFamily.current
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CharacterLimitedTextField(
                    state = textState,
                    label = "Snippet",
                    maxLength = 15,
                    onSubmit = {
                        val trimmed = textState.text.toString().trim()
                        if (trimmed.isNotBlank()) {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            onAdd(trimmed)
                            onClose()
                        }
                    }
                )

                if (filteredSuggestions.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(filteredSuggestions) { suggestion ->
                            val isSelected = currentText.trim().equals(suggestion, ignoreCase = true)
                            InputChip(
                                selected = isSelected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    if (isSelected) {
                                        textState.setTextAndPlaceCursorAtEnd("")
                                    } else {
                                        textState.setTextAndPlaceCursorAtEnd(suggestion)
                                    }
                                },
                                label = {
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = LocalAppFontFamily.current,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                },
                                shapes = InputChipDefaults.shapes(shape = RoundedCornerShape(12.dp)),
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.TextSnippet,
                                        contentDescription = null,
                                        modifier = Modifier.size(InputChipDefaults.IconSize)
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear snippet",
                                            modifier = Modifier.size(InputChipDefaults.IconSize)
                                        )
                                    }
                                } else {
                                    null
                                }
                            )
                        }
                    }
                }
            }
        }
    )
}

/**
 * Shared single-line Material 3 [OutlinedTextField] with a [maxLength] limit
 * and supporting-text character counter.
 */
@Composable
internal fun CharacterLimitedOutlinedTextField(
    state: androidx.compose.foundation.text.input.TextFieldState,
    label: String,
    maxLength: Int = 15,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    CharacterLimitedTextField(
        state = state,
        label = label,
        maxLength = maxLength,
        onSubmit = onSubmit,
        outlined = true,
        modifier = modifier
    )
}

/**
 * Shared single-line Material 3 text field (filled [TextField] by default, or [OutlinedTextField]
 * when [outlined] is true) with a [maxLength] limit and supporting-text character counter.
 */
@Composable
internal fun CharacterLimitedTextField(
    state: androidx.compose.foundation.text.input.TextFieldState,
    label: String,
    maxLength: Int = 15,
    onSubmit: () -> Unit,
    outlined: Boolean = false,
    modifier: Modifier = Modifier
) {
    val inputTransformation = InputTransformation.maxLength(maxLength)
    val textStyle = LocalTextStyle.current.copy(fontFamily = LocalAppFontFamily.current)
    val labelContent: @Composable TextFieldLabelScope.() -> Unit = {
        Text(label, fontFamily = LocalAppFontFamily.current)
    }
    val supportingContent: @Composable () -> Unit = {
        Text(
            text = "${state.text.length}/$maxLength",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.End,
            color = if (state.text.length >= maxLength) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
    val keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
    val fieldModifier = Modifier.fillMaxWidth().then(modifier)

    if (outlined) {
        OutlinedTextField(
            state = state,
            inputTransformation = inputTransformation,
            textStyle = textStyle,
            label = labelContent,
            lineLimits = TextFieldLineLimits.SingleLine,
            supportingText = supportingContent,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = { onSubmit() },
            modifier = fieldModifier
        )
    } else {
        TextField(
            state = state,
            inputTransformation = inputTransformation,
            textStyle = textStyle,
            label = labelContent,
            lineLimits = TextFieldLineLimits.SingleLine,
            supportingText = supportingContent,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = { onSubmit() },
            shape = TextFieldDefaults.roundedShape,
            colors = TextFieldDefaults.tonalColors().copy(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceBright
            ),
            modifier = fieldModifier
        )
    }
}
