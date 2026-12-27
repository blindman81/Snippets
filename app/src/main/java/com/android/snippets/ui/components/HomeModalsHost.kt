@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.snippets.model.Photo
import com.android.snippets.ui.components.modals.SaveShareFormatDialog
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.Motion
import com.android.snippets.viewmodel.SnippetsViewModel

@Composable
fun HomeModalsHost(
    viewModel: SnippetsViewModel,
    deletingBox: String? = null,
    onDismissDeleteBox: () -> Unit = {},
    onConfirmDeleteBox: (String) -> Unit = {},
    namingBox: String? = null,
    onDismissNameBox: () -> Unit = {},
    onConfirmNameBox: (String, String?) -> Unit = { _, _ -> },
    modalPhoto: Photo? = null,
    showAddModal: Boolean = false,
    onCloseAddModal: () -> Unit = {},
    showDeleteModal: Boolean = false,
    onCloseDeleteModal: () -> Unit = {},
    showEditPhotoDialog: Boolean = false,
    onCloseEditPhotoDialog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingExportRequest = uiState.pendingExportRequest
    if (pendingExportRequest != null) {
        val isShare = pendingExportRequest !is SnippetsViewModel.PendingExportRequest.SavePhoto
        SaveShareFormatDialog(
            isShare = isShare,
            requestKey = pendingExportRequest,
            onConfirm = { format ->
                viewModel.confirmExport(context, format)
            },
            onDismiss = {
                viewModel.dismissExportDialog()
            }
        )
    }

    deletingBox?.let { box ->
        val boxDisplayName = com.android.snippets.logic.BoxManager.getBoxDisplayName(
            box = box,
            userBoxes = viewModel.userBoxes,
            boxNames = viewModel.boxNames
        )
        val homeDisplayName = com.android.snippets.logic.BoxManager.getBoxDisplayName(
            box = "Box",
            userBoxes = viewModel.userBoxes,
            boxNames = viewModel.boxNames
        )
        AlertDialog(
            onDismissRequest = onDismissDeleteBox,
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onConfirmDeleteBox(box)
                    }
                ) {
                    Text("Delete", fontFamily = LocalAppFontFamily.current)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                        onDismissDeleteBox()
                    }
                ) {
                    Text("Cancel", fontFamily = LocalAppFontFamily.current)
                }
            },
            title = {
                Text(
                    text = "Delete $boxDisplayName?",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = LocalAppFontFamily.current,
                        letterSpacing = (-0.5).sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    fontFamily = LocalAppFontFamily.current
                )
            },
            text = {
                Text(
                    text = "Your photos will still be in $homeDisplayName.",
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = LocalAppFontFamily.current),
                    fontFamily = LocalAppFontFamily.current,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
    }

    namingBox?.let { box ->
        val customName = when (box) {
            "Box", "Home" -> viewModel.boxNames["Box"] ?: viewModel.boxNames["Home"]
            else -> viewModel.boxNames[box]
        }
        val displayName = com.android.snippets.logic.BoxManager.getBoxDisplayName(
            box = box,
            userBoxes = viewModel.userBoxes,
            boxNames = viewModel.boxNames
        )
        val defaultName = com.android.snippets.logic.BoxManager.getBoxDisplayName(
            box = box,
            userBoxes = viewModel.userBoxes,
            boxNames = emptyMap()
        )
        NameBoxDialog(
            initialName = displayName,
            onDismiss = onDismissNameBox,
            onSave = { name ->
                val resolvedName = if (customName == null && name == defaultName) null else name
                onConfirmNameBox(box, resolvedName)
            }
        )
    }

    var lastModalPhoto by remember { mutableStateOf<Photo?>(null) }
    if (modalPhoto != null) {
        lastModalPhoto = modalPhoto
    }
    val targetPhoto = modalPhoto ?: lastModalPhoto
    val currentModalPhoto = targetPhoto?.let { p -> viewModel.photos.find { it.id == p.id } ?: p }
    val isModalActive = modalPhoto != null && (showAddModal || showDeleteModal || showEditPhotoDialog)

    CapturedAnimatedVisibility(
        visible = isModalActive,
        enter = Motion.fadeEnter(),
        exit = Motion.fadeExit(),
        modifier = modifier.zIndex(999f),
        label = "HomeModalHostCapturedVisibility"
    ) {
        if (currentModalPhoto != null) {
            if (showAddModal) {
                AddSnippetsDialog(
                    photo = currentModalPhoto,
                    onAdd = { name -> viewModel.updateSnippets(currentModalPhoto.id, name) },
                    onClose = onCloseAddModal,
                    viewModel = viewModel
                )
            }
            if (showDeleteModal) {
                DeleteConfirmationDialog(
                    count = 1,
                    hasPublicPhotos = currentModalPhoto.isPublic,
                    onDismiss = onCloseDeleteModal,
                    onConfirm = { unpublish ->
                        viewModel.deletePhoto(currentModalPhoto.id, unpublish = unpublish)
                        if (viewModel.activePhotoId == currentModalPhoto.id) {
                            viewModel.activePhotoId = null
                        }
                        onCloseDeleteModal()
                    }
                )
            }
            if (showEditPhotoDialog) {
                val nameSuggestions = remember(viewModel.photos, currentModalPhoto.name) {
                    val seen = HashSet<String>()
                    currentModalPhoto.name?.trim()?.takeIf { it.isNotBlank() }?.let {
                        seen.add(it.lowercase())
                    }
                    viewModel.photos
                        .asSequence()
                        .mapNotNull { it.name?.trim()?.takeIf { name -> name.isNotBlank() } }
                        .filter { seen.add(it.lowercase()) }
                        .sortedWith(String.CASE_INSENSITIVE_ORDER)
                        .toList()
                }
                EditPhotoDialog(
                    initialName = currentModalPhoto.name,
                    nameSuggestions = nameSuggestions,
                    initialLocationName = currentModalPhoto.locationName,
                    locationSuggestions = viewModel.allUniqueLocations,
                    photoId = currentModalPhoto.id,
                    initialIsPublic = currentModalPhoto.isPublic,
                    onTogglePublic = { isPublic ->
                        viewModel.setPhotoPublic(currentModalPhoto.id, isPublic)
                    },
                    initialRating = currentModalPhoto.rating,
                    initialSnippets = currentModalPhoto.snippets,
                    onDismiss = onCloseEditPhotoDialog,
                    onSave = { name, locationName, rating, snippets ->
                        viewModel.updatePhotoDetails(
                            photoId = currentModalPhoto.id,
                            name = name,
                            locationName = locationName,
                            rating = rating,
                            snippets = snippets
                        )
                        onCloseEditPhotoDialog()
                    }
                )
            }
        }
    }
}
