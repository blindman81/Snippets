package com.android.snippets.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.viewmodel.SnippetSortType

/**
 * Connected Material 3 toggle button group for choosing how snippets are sorted.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SnippetsSortButtonGroup(
    currentSortType: SnippetSortType,
    onSelectSortType: (SnippetSortType) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    val contentPadding = FilledTonalToggleButtonDefaults.contentPaddingFor(
        buttonSize = FilledTonalToggleButtonDefaults.size,
        hasStartIcon = false
    )
    val compressionLimit = contentPadding.calculateEndPadding(layoutDirection)
    val sortOptions = remember {
        listOf(
            SnippetSortType.New to "New",
            SnippetSortType.Old to "Old",
            SnippetSortType.Emoji to "Emoji",
            SnippetSortType.AZ to "A-Z"
        )
    }

    ButtonGroup(
        overflowIndicator = { menuState ->
            ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
        },
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically
    ) {
        sortOptions.forEachIndexed { index, (sortType, label) ->
            customItem(
                buttonGroupContent = {
                    val interactionSource = remember { MutableInteractionSource() }
                    val isSelected = currentSortType == sortType
                    val shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        sortOptions.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    }

                    FilledTonalToggleButton(
                        checked = isSelected,
                        onCheckedChange = {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                onSelectSortType(sortType)
                            }
                        },
                        shapes = shapes,
                        contentPadding = contentPadding,
                        interactionSource = interactionSource,
                        modifier = Modifier
                            .weight(1f)
                            .animateWidth(
                                interactionSource = interactionSource,
                                compressionLimit = compressionLimit
                            )
                            .semantics { role = Role.RadioButton }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = LocalAppFontFamily.current,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                menuContent = { state ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            state.dismiss()
                            onSelectSortType(sortType)
                        }
                    )
                }
            )
        }
    }
}
