package com.android.snippets.ui.components.modals

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.ln.android.snippets.R

@Composable
fun RequestTileServiceDialog(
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
                Text("Add", fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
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
        icon = {
            Icon(
                painter = painterResource(id = R.drawable.ic_qs_add_photo),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
        },
        title = {
            Text(
                text = stringResource(id = R.string.request_tile_title),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = LocalAppFontFamily.current,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                fontFamily = LocalAppFontFamily.current
            )
        },
        text = {
            Text(
                text = stringResource(id = R.string.request_tile_description),
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = LocalAppFontFamily.current),
                fontFamily = LocalAppFontFamily.current,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    )
}
