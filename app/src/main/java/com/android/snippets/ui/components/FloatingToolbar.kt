package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarScrollBehavior
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.snippets.viewmodel.SnippetsUiState
import com.android.snippets.viewmodel.SnippetsViewModel

/**
 * Material 3 Expressive [HorizontalFloatingToolbar] for photo selection and box
 * assignment/removal modes. Supports [scrollBehavior].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SelectionFloatingToolbar(
    viewModel: SnippetsViewModel,
    onDeleteClick: () -> Unit,
    bottomPadding: Dp = 16.dp,
    scrollBehavior: FloatingToolbarScrollBehavior? = null,
    modifier: Modifier = Modifier,
    uiState: SnippetsUiState = viewModel.uiState.collectAsStateWithLifecycle().value
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    val isAddOrRemovePhotos = uiState.pendingBoxAssignment != null || uiState.pendingBoxRemoval != null

    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh

    val toolbarColors = FloatingToolbarDefaults.standardFloatingToolbarColors(
        toolbarContainerColor = containerColor
    )

    Box(modifier = modifier.fillMaxSize()) {
        HorizontalFloatingToolbar(
            expanded = true,
            colors = toolbarColors,
            scrollBehavior = scrollBehavior,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = -bottomPadding)
        ) {
            ActionTooltipBox(tooltip = "Close") { _ ->
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        viewModel.clearSelection()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close"
                    )
                }
            }

            if (isAddOrRemovePhotos) {
                ActionTooltipBox(tooltip = "Confirm") { _ ->
                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            if (uiState.pendingBoxAssignment != null) {
                                viewModel.confirmBoxAssignment()
                            } else if (uiState.pendingBoxRemoval != null) {
                                viewModel.confirmBoxRemoval()
                            }
                        },
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Confirm"
                        )
                    }
                }
            } else {
                ActionTooltipBox(tooltip = "Share") { _ ->
                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            viewModel.shareSelectedPhotos(context)
                        },
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share"
                        )
                    }
                }

                ActionTooltipBox(tooltip = "Delete") { _ ->
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Reject)
                            onDeleteClick()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete"
                        )
                    }
                }
            }
        }
    }
}
