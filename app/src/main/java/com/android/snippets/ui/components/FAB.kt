package com.android.snippets.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.DrawableRes
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import com.ln.android.snippets.R
import kotlin.coroutines.cancellation.CancellationException

/**
 * Standard 56x56 Material 3 Floating Action Button.
 * Stays persistent above scrolling content (does not hide on scroll).
 */
@Composable
fun SnippetsFAB(
    @DrawableRes icon: Int,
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
            painter = painterResource(id = icon),
            contentDescription = contentDescription
        )
    }
}

/**
 * Material 3 Expressive Floating Action Button Menu for adding photos from the picker or
 * capturing a new photo with the camera.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SnippetsFABMenu(
    onAddPhotos: () -> Unit,
    onCapturePhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }

    PredictiveBackHandler(enabled = expanded) { progress ->
        try {
            progress.collect { }
            expanded = false
        } catch (_: CancellationException) {}
    }

    FloatingActionButtonMenu(
        expanded = expanded,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    expanded = !expanded
                }
            ) {
                val iconRes = if (checkedProgress > 0.5f) {
                    R.drawable.ic_close
                } else {
                    R.drawable.ic_add_symbol
                }
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = if (expanded) "Close menu" else "Add",
                    modifier = Modifier.animateIcon({ checkedProgress })
                )
            }
        },
        modifier = modifier
    ) {
        FloatingActionButtonMenuItem(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                expanded = false
                onAddPhotos()
            },
            icon = {
                Icon(
                    painter = painterResource(id = R.drawable.ic_add_a_photo),
                    contentDescription = null
                )
            },
            text = { Text("Add photos") }
        )
        FloatingActionButtonMenuItem(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                expanded = false
                onCapturePhoto()
            },
            icon = {
                Icon(
                    painter = painterResource(id = R.drawable.ic_camera_rounded_outlined),
                    contentDescription = null
                )
            },
            text = { Text("Capture photo") }
        )
    }
}
