package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.android.snippets.model.Photo
import com.ln.android.snippets.R

/**
 * Material 3 Expressive vibrant dropdown menu for [PhotoSplitButton] actions.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PhotoSplitButtonMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    photo: Photo,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEditPhoto: () -> Unit,
    onSnippets: () -> Unit,
    onDelete: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    val hasSnippets = photo.snippets.isNotEmpty()
    val isFavorite = photo.isFavorite

    // Compensate for minimumInteractiveComponentSize touch padding around the Small split button
    // so the menu sits with a 2dp visual gap below the button.
    val minTouchSize = LocalMinimumInteractiveComponentSize.current
    val verticalTouchPadding = ((minTouchSize - SplitButtonDefaults.SmallContainerHeight) / 2)
        .coerceAtLeast(0.dp)
    val popupPositionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
        dropdownMenuAnchorPosition = MenuAnchorPosition.Below,
        offset = DpOffset(0.dp, 2.dp - verticalTouchPadding)
    )

    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        popupPositionProvider = popupPositionProvider
    ) {
        val groupCount = 3
        val itemColors = MenuDefaults.itemVibrantColors()
        val selectableColors = MenuDefaults.selectableItemVibrantColors()

        DropdownMenuGroup(
            shapes = MenuDefaults.groupShape(0, groupCount),
            containerColor = MenuDefaults.groupVibrantContainerColor
        ) {
            DropdownMenuItem(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onDismissRequest()
                    onEditPhoto()
                },
                text = { Text("Edit photo") },
                shape = MenuDefaults.itemShape(0, 1).shape,
                colors = itemColors,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                    )
                }
            )
        }

        Spacer(Modifier.height(MenuDefaults.GroupSpacing))

        DropdownMenuGroup(
            shapes = MenuDefaults.groupShape(1, groupCount),
            containerColor = MenuDefaults.groupVibrantContainerColor
        ) {
            DropdownMenuItem(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onDismissRequest()
                    onDownload()
                },
                text = { Text("Download") },
                shape = MenuDefaults.itemShape(0, 3).shape,
                enabled = hasSnippets,
                colors = itemColors,
                leadingIcon = {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_download_symbol),
                        contentDescription = null,
                        modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                    )
                }
            )
            DropdownMenuItem(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onDismissRequest()
                    onShare()
                },
                text = { Text("Share") },
                shape = MenuDefaults.itemShape(1, 3).shape,
                enabled = hasSnippets,
                colors = itemColors,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                    )
                }
            )
            CheckableDropdownMenuItem(
                checked = isFavorite,
                onCheckedChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onDismissRequest()
                    onToggleFavorite()
                },
                text = { Text(if (isFavorite) "Unfavorite" else "Favorite") },
                shapes = MenuDefaults.itemShape(2, 3),
                colors = selectableColors,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                    )
                },
                checkedLeadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                    )
                }
            )
        }

        Spacer(Modifier.height(MenuDefaults.GroupSpacing))

        DropdownMenuGroup(
            shapes = MenuDefaults.groupShape(2, groupCount),
            containerColor = MenuDefaults.groupVibrantContainerColor
        ) {
            DropdownMenuItem(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onDismissRequest()
                    onSnippets()
                },
                text = { Text("Snippets") },
                shape = MenuDefaults.itemShape(0, 2).shape,
                enabled = hasSnippets,
                colors = itemColors,
                leadingIcon = {
                    Icon(
                        imageVector = if (hasSnippets) Icons.AutoMirrored.Rounded.TextSnippet else Icons.AutoMirrored.Outlined.TextSnippet,
                        contentDescription = null,
                        modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                    )
                }
            )
            DropdownMenuItem(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onDismissRequest()
                    onDelete()
                },
                text = { Text("Delete") },
                shape = MenuDefaults.itemShape(1, 2).shape,
                colors = itemColors,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                    )
                }
            )
        }
    }
}
