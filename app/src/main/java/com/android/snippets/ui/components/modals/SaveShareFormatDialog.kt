package com.android.snippets.ui.components.modals

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.android.snippets.ui.components.rememberTonalToggleButtonHighlightColors
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.ExportFormat

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SaveShareFormatDialog(
    isShare: Boolean,
    requestKey: Any,
    onConfirm: (ExportFormat) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    var selectedFormat by remember(requestKey) { mutableStateOf(ExportFormat.PNG) }

    val options = listOf(
        ExportFormat.PNG to "PNG",
        ExportFormat.MP4 to "MP4"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isShare) "Share as" else "Save as",
                fontFamily = LocalAppFontFamily.current,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            ButtonGroup(
                overflowIndicator = { menuState ->
                    ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
                },
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                options.forEachIndexed { index, (format, label) ->
                    customItem(
                        buttonGroupContent = {
                            val interactionSource = remember { MutableInteractionSource() }
                            val shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                else -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            }
                            val contentPadding = FilledTonalToggleButtonDefaults.contentPaddingFor(
                                buttonSize = FilledTonalToggleButtonDefaults.size,
                                hasStartIcon = false
                            )
                            val compressionLimit = contentPadding.calculateEndPadding(layoutDirection)
                            val isSelected = selectedFormat == format

                            FilledTonalToggleButton(
                                checked = isSelected,
                                onCheckedChange = {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        selectedFormat = format
                                    }
                                },
                                interactionSource = interactionSource,
                                colors = rememberTonalToggleButtonHighlightColors(
                                    interactionSource = interactionSource,
                                    isSelected = isSelected
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .animateWidth(
                                        interactionSource = interactionSource,
                                        compressionLimit = compressionLimit
                                    )
                                    .semantics { role = Role.RadioButton },
                                shapes = shapes,
                                contentPadding = contentPadding
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = LocalAppFontFamily.current,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        },
                        menuContent = {}
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onConfirm(selectedFormat)
                }
            ) {
                Text(
                    text = if (isShare) "Share" else "Save",
                    fontFamily = LocalAppFontFamily.current,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    fontFamily = LocalAppFontFamily.current,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}
