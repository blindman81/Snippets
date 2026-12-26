// Full-screen dialog (Material 3) for editing photo details.
package com.android.snippets.ui.components

import android.content.Context
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.StarHalf
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.android.snippets.data.preferences.PhotoPrivacyPrefs
import com.android.snippets.data.repository.GroupStore
import com.android.snippets.ui.theme.LocalAppFontFamily
import kotlinx.coroutines.launch

private const val MAX_PHOTO_NAME_LENGTH = 25
private const val MAX_LOCATION_NAME_LENGTH = 25
private const val MAX_RATING = 5

/**
 * Full-screen Material 3 dialog for editing a photo's name, location (with per-photo public
 * location visibility), rating, public/group visibility settings, and snippets.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun EditPhotoDialog(
    initialName: String?,
    nameSuggestions: List<String> = emptyList(),
    initialLocationName: String? = null,
    locationSuggestions: List<String> = emptyList(),
    photoId: String = "",
    initialIsPublic: Boolean = false,
    onTogglePublic: (Boolean) -> Unit = {},
    initialRating: Int,
    initialSnippets: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (name: String?, locationName: String?, rating: Int, snippets: List<String>) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()

    // --- Photo Name State ---
    val nameState = rememberTextFieldState(initialName ?: "")
    val currentNameText = nameState.text.toString()
    val filteredNameSuggestions = remember(currentNameText, nameSuggestions) {
        val query = currentNameText.trim()
        if (query.isBlank()) {
            nameSuggestions
        } else {
            nameSuggestions.filter {
                it.contains(query, ignoreCase = true)
            }
        }
    }

    // --- Location State ---
    val startingLocationName = remember(initialLocationName) {
        initialLocationName?.trim()?.takeIf { it.isNotBlank() } ?: ""
    }

    val locationTextState = rememberTextFieldState(startingLocationName)
    val currentLocationText = locationTextState.text.toString()
    var showLocationInPublicLiveShots by remember(photoId) {
        mutableStateOf(PhotoPrivacyPrefs.isLocationShownInPublicLiveShots(context, photoId))
    }
    var isLiveShotPublic by remember(photoId, initialIsPublic) {
        mutableStateOf(initialIsPublic)
    }
    val initialHideFromGroups = remember(photoId) {
        if (photoId.isBlank()) false else !GroupStore.isPhotoShownInGroups(context, photoId)
    }
    var hideFromGroups by remember(photoId, initialHideFromGroups) {
        mutableStateOf(initialHideFromGroups)
    }
    val filteredLocationSuggestions = remember(
        currentLocationText,
        locationSuggestions
    ) {
        if (currentLocationText.isBlank()) {
            locationSuggestions
        } else {
            val query = currentLocationText.trim()
            locationSuggestions.filter { suggestion ->
                suggestion.contains(query, ignoreCase = true)
            }
        }
    }

    // --- Rating & Snippets State ---
    val coercedInitialRating = initialRating.coerceIn(0, MAX_RATING)
    var selectedRating by remember(coercedInitialRating) { mutableIntStateOf(coercedInitialRating) }
    var currentSnippets by remember(initialSnippets) { mutableStateOf(initialSnippets) }

    var showDiscardDialog by remember { mutableStateOf(false) }

    val hasUnsavedChanges = run {
        val currentName = nameState.text.toString().trim().takeIf { it.isNotBlank() }
        val initialTrimmedName = initialName?.trim()?.takeIf { it.isNotBlank() }
        val currentLocationName = locationTextState.text.toString().trim()
            .takeIf { it.isNotBlank() }
        val initialCleanLocation = startingLocationName.trim().takeIf { it.isNotBlank() }
        currentName != initialTrimmedName ||
            currentLocationName != initialCleanLocation ||
            selectedRating != coercedInitialRating ||
            currentSnippets != initialSnippets
    }

    val requestDismiss = {
        if (hasUnsavedChanges) {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            showDiscardDialog = true
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
            onDismiss()
        }
    }

    val saveAll = {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        focusManager.clearFocus()
        val trimmedName = nameState.text.toString().trim().takeIf { it.isNotBlank() }
        val trimmedLocationName = locationTextState.text.toString().trim()
            .takeIf { it.isNotBlank() }
        PhotoPrivacyPrefs.setLocationShownInPublicLiveShots(context, photoId, showLocationInPublicLiveShots)
        if (photoId.isNotBlank() && hideFromGroups != initialHideFromGroups) {
            GroupStore.togglePhotoShownInGroups(context, photoId)
        }
        if (isLiveShotPublic != initialIsPublic) {
            onTogglePublic(isLiveShotPublic)
        }
        onSave(trimmedName, trimmedLocationName, selectedRating, currentSnippets)
    }

    Dialog(
        onDismissRequest = requestDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                topBar = {
                    SmallFlexibleAppBar(
                        title = "Edit photo",
                        navigationIcon = Icons.Rounded.Close,
                        navigationContentDescription = "Close",
                        onNavigationClick = requestDismiss,
                        useStandardNavigationIconButton = true,
                        actions = {
                            Button(
                                onClick = saveAll,
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.padding(end = 8.dp)
                            ) {
                                Text(
                                    text = "Save",
                                    fontFamily = LocalAppFontFamily.current
                                )
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                // Photo name
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextField(
                        state = nameState,
                        inputTransformation = InputTransformation.maxLength(MAX_PHOTO_NAME_LENGTH),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = LocalTextStyle.current.copy(fontFamily = LocalAppFontFamily.current),
                        label = { Text("Photo name", fontFamily = LocalAppFontFamily.current) },
                        placeholder = { Text("Photo name", fontFamily = LocalAppFontFamily.current) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Label,
                                contentDescription = null
                            )
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            trailingIcon = {
                                IconButton(onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    coroutineScope.launch {
                                        val textToPaste = readClipboardText(context, clipboard)
                                        if (!textToPaste.isNullOrBlank()) {
                                            nameState.setTextAndPlaceCursorAtEnd(
                                                textToPaste.trim().replace("\n", " ").replace("\r", "").take(MAX_PHOTO_NAME_LENGTH)
                                            )
                                        }
                                    }
                                }) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                                }
                            },
                            supportingText = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "*required",
                                        fontFamily = LocalAppFontFamily.current,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${nameState.text.length}/$MAX_PHOTO_NAME_LENGTH",
                                        color = if (nameState.text.length >= MAX_PHOTO_NAME_LENGTH) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            },
                            shape = TextFieldDefaults.roundedShape,
                            colors = TextFieldDefaults.tonalColors().copy(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceBright
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (filteredNameSuggestions.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(filteredNameSuggestions, key = { it }) { suggestion ->
                                    val isSelected = currentNameText.trim().equals(
                                        suggestion.take(MAX_PHOTO_NAME_LENGTH),
                                        ignoreCase = true
                                    )
                                    InputChip(
                                        selected = isSelected,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            if (isSelected) {
                                                nameState.setTextAndPlaceCursorAtEnd("")
                                            } else {
                                                nameState.setTextAndPlaceCursorAtEnd(suggestion.take(MAX_PHOTO_NAME_LENGTH))
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = suggestion,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = LocalAppFontFamily.current
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        shapes = InputChipDefaults.shapes(shape = RoundedCornerShape(12.dp)),
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Label,
                                                contentDescription = null,
                                                modifier = Modifier.size(InputChipDefaults.IconSize)
                                            )
                                        },
                                        trailingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Clear name",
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

                // Location
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextField(
                        state = locationTextState,
                        inputTransformation = InputTransformation.maxLength(MAX_LOCATION_NAME_LENGTH),
                        textStyle = LocalTextStyle.current.copy(fontFamily = LocalAppFontFamily.current),
                        label = { Text("Location name", fontFamily = LocalAppFontFamily.current) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null
                            )
                        },
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            trailingIcon = {
                                IconButton(onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    coroutineScope.launch {
                                        val textToPaste = readClipboardText(context, clipboard)
                                        if (!textToPaste.isNullOrBlank()) {
                                            locationTextState.setTextAndPlaceCursorAtEnd(
                                                textToPaste.trim().replace("\n", " ").replace("\r", "").take(MAX_LOCATION_NAME_LENGTH)
                                            )
                                        }
                                    }
                                }) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                                }
                            },
                            supportingText = {
                                Text(
                                    text = "${locationTextState.text.length}/$MAX_LOCATION_NAME_LENGTH",
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.End,
                                    color = if (locationTextState.text.length >= MAX_LOCATION_NAME_LENGTH) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            },
                            shape = TextFieldDefaults.roundedShape,
                            colors = TextFieldDefaults.tonalColors().copy(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceBright
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (filteredLocationSuggestions.isNotEmpty()) {
                            CompositionLocalProvider(
                                LocalRippleConfiguration provides RippleConfiguration(color = MaterialTheme.colorScheme.primary)
                            ) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(filteredLocationSuggestions, key = { it }) { suggestion ->
                                        val displayName = suggestion
                                        val chipInteractionSource = remember { MutableInteractionSource() }
                                        val isSelected = currentLocationText.trim().equals(displayName, ignoreCase = true)
                                        InputChip(
                                            selected = isSelected,
                                            interactionSource = chipInteractionSource,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                if (isSelected) {
                                                    locationTextState.setTextAndPlaceCursorAtEnd("")
                                                } else {
                                                    locationTextState.setTextAndPlaceCursorAtEnd(displayName)
                                                }
                                            },
                                            label = {
                                                Text(
                                                    text = displayName,
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontFamily = LocalAppFontFamily.current
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            shapes = InputChipDefaults.shapes(shape = RoundedCornerShape(12.dp)),
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Place,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(InputChipDefaults.IconSize)
                                                )
                                            },
                                            trailingIcon = if (isSelected) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "Clear location",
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

                    val locCheckPainter = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.Check)
                    val locClosePainter = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.Close)
                    ExpressiveSegmentedListItem(
                        index = 0,
                        count = 1,
                        label = "Show location name in public live shots",
                        labelMaxLines = 2,
                        trailingContent = {
                            androidx.compose.material3.Switch(
                                checked = showLocationInPublicLiveShots,
                                onCheckedChange = {
                                    haptic.performHapticFeedback(
                                        if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                                    )
                                    showLocationInPublicLiveShots = it
                                },
                                colors = androidx.compose.material3.SwitchDefaults.colors(
                                    checkedIconColor = MaterialTheme.colorScheme.primary
                                ),
                                thumbContent = {
                                    Icon(
                                        painter = if (showLocationInPublicLiveShots) locCheckPainter else locClosePainter,
                                        contentDescription = null,
                                        modifier = Modifier.size(androidx.compose.material3.SwitchDefaults.IconSize)
                                    )
                                }
                            )
                        },
                        onClick = {
                            val next = !showLocationInPublicLiveShots
                            haptic.performHapticFeedback(
                                if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                            )
                            showLocationInPublicLiveShots = next
                        }
                    )
                }

                // Rate photo
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    SectionHeader(
                        title = "Rate photo",
                        startPadding = 8.dp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    val ratingOptions = listOf(
                        Triple("Half star", Icons.AutoMirrored.Rounded.StarHalf, 3),
                        Triple("Full star", Icons.Rounded.Star, MAX_RATING)
                    )
                    val ratingContentPadding = FilledTonalToggleButtonDefaults.contentPaddingFor(
                        buttonSize = FilledTonalToggleButtonDefaults.size,
                        hasStartIcon = true
                    )

                    ButtonGroup(
                        overflowIndicator = { menuState ->
                            ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ratingOptions.forEach { (label, icon, targetRating) ->
                            val isSelected = if (targetRating == MAX_RATING) {
                                selectedRating in 4..MAX_RATING
                            } else {
                                selectedRating in 1..3
                            }
                            customItem(
                                buttonGroupContent = {
                                    val interactionSource = remember { MutableInteractionSource() }
                                    FilledTonalToggleButton(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            selectedRating = if (checked) targetRating else 0
                                        },
                                        contentPadding = ratingContentPadding,
                                        interactionSource = interactionSource,
                                        modifier = Modifier
                                            .weight(1f)
                                            .animateWidth(interactionSource)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(ButtonDefaults.IconSize)
                                        )
                                        Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = LocalAppFontFamily.current
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                menuContent = { state ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = label,
                                                fontFamily = LocalAppFontFamily.current
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            selectedRating = if (isSelected) 0 else targetRating
                                            state.dismiss()
                                        }
                                    )
                                }
                            )
                        }
                    }
                }

                // Public
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    SectionHeader(
                        title = "Public",
                        startPadding = 8.dp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    val checkPainter = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.Check)
                    val closePainter = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.Close)
                    ExpressiveSegmentedListItem(
                        index = 0,
                        count = 2,
                        label = "Make live shot public",
                        labelMaxLines = 2,
                        trailingContent = {
                            androidx.compose.material3.Switch(
                                checked = isLiveShotPublic,
                                onCheckedChange = {
                                    haptic.performHapticFeedback(
                                        if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                                    )
                                    isLiveShotPublic = it
                                },
                                colors = androidx.compose.material3.SwitchDefaults.colors(
                                    checkedIconColor = MaterialTheme.colorScheme.primary
                                ),
                                thumbContent = {
                                    Icon(
                                        painter = if (isLiveShotPublic) checkPainter else closePainter,
                                        contentDescription = null,
                                        modifier = Modifier.size(androidx.compose.material3.SwitchDefaults.IconSize)
                                    )
                                }
                            )
                        },
                        onClick = {
                            val next = !isLiveShotPublic
                            haptic.performHapticFeedback(
                                if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                            )
                            isLiveShotPublic = next
                        }
                    )
                    ExpressiveSegmentedListItem(
                        index = 1,
                        count = 2,
                        label = "Hide from groups",
                        labelMaxLines = 2,
                        trailingContent = {
                            androidx.compose.material3.Switch(
                                checked = hideFromGroups,
                                onCheckedChange = {
                                    haptic.performHapticFeedback(
                                        if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                                    )
                                    hideFromGroups = it
                                },
                                colors = androidx.compose.material3.SwitchDefaults.colors(
                                    checkedIconColor = MaterialTheme.colorScheme.primary
                                ),
                                thumbContent = {
                                    Icon(
                                        painter = if (hideFromGroups) checkPainter else closePainter,
                                        contentDescription = null,
                                        modifier = Modifier.size(androidx.compose.material3.SwitchDefaults.IconSize)
                                    )
                                }
                            )
                        },
                        onClick = {
                            val next = !hideFromGroups
                            haptic.performHapticFeedback(
                                if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                            )
                            hideFromGroups = next
                        }
                    )
                }

                // Snippets
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    SectionHeader(
                        title = "Snippets",
                        startPadding = 8.dp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    if (currentSnippets.isEmpty()) {
                        NoSnippetsYetText(
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            currentSnippets.forEach { snippet ->
                                InputChip(
                                    selected = true,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        currentSnippets = currentSnippets - snippet
                                    },
                                    label = {
                                        Text(
                                            text = snippet,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = LocalAppFontFamily.current
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove snippet",
                                            modifier = Modifier.size(InputChipDefaults.IconSize)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showDiscardDialog) {
            AlertDialog(
                onDismissRequest = { showDiscardDialog = false },
                title = {
                    Text(
                        text = "Discard unsaved changes?",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = LocalAppFontFamily.current,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        fontFamily = LocalAppFontFamily.current
                    )
                },
                text = {
                    Text(
                        text = "Your changes to this photo won't be saved.",
                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = LocalAppFontFamily.current),
                        fontFamily = LocalAppFontFamily.current,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            showDiscardDialog = false
                            onDismiss()
                        }
                    ) {
                        Text("Discard", fontFamily = LocalAppFontFamily.current)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                            showDiscardDialog = false
                        }
                    ) {
                        Text("Keep editing", fontFamily = LocalAppFontFamily.current)
                    }
                }
            )
        }
        }
    }
}

private suspend fun readClipboardText(
    context: Context,
    clipboard: Clipboard
): String? {
    val clipEntry = clipboard.getClipEntry()
    return clipEntry?.clipData
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
        ?: run {
            val sysClipboard =
                context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            sysClipboard?.primaryClip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(context)
                ?.toString()
        }
}
