package com.android.snippets.ui.components

import android.content.Context
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.LocationUtils
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.ln.android.snippets.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_PHOTO_NAME_LENGTH = 25
private const val MAX_RATING = 5

/**
 * Full-screen Material 3 dialog for editing a photo's name, location, and rating.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EditPhotoDialog(
    initialName: String?,
    nameSuggestions: List<String> = emptyList(),
    initialLink: String?,
    initialLocationName: String? = null,
    locationSuggestions: List<String> = emptyList(),
    locationNames: Map<String, String> = emptyMap(),
    initialRating: Int,
    onDismiss: () -> Unit,
    onSave: (name: String?, link: String, locationName: String?, rating: Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)

    // --- Photo Name State ---
    val nameState = rememberTextFieldState(initialName ?: "")
    val currentNameText = nameState.text.toString()
    val filteredNameSuggestions = remember(currentNameText, nameSuggestions, initialName) {
        val initialTrimmed = initialName?.trim()
        val baseList = if (!initialTrimmed.isNullOrBlank()) {
            nameSuggestions.filter { !it.equals(initialTrimmed, ignoreCase = true) }
        } else {
            nameSuggestions
        }
        val query = currentNameText.trim()
        if (query.isBlank()) {
            baseList
        } else {
            baseList.filter {
                it.contains(query, ignoreCase = true) && !it.equals(query, ignoreCase = true)
            }
        }
    }

    // --- Location State ---
    val startingLocationName = remember(initialLocationName, initialLink, locationNames) {
        val direct = initialLocationName?.trim()?.takeIf { it.isNotBlank() }
            ?: initialLink?.let { locationNames[it] }
            ?: initialLink?.let { LocationUtils.extractPlaceNameFromLink(it, context) }
        if (!direct.isNullOrBlank()) {
            LocationUtils.cleanLocationName(direct)
        } else if (
            initialLink != null &&
            !initialLink.startsWith("http://", ignoreCase = true) &&
            !initialLink.startsWith("https://", ignoreCase = true)
        ) {
            LocationUtils.cleanLocationName(initialLink)
        } else {
            ""
        }
    }

    val locationTextState = rememberTextFieldState(startingLocationName)
    var skipNextLocationTextEffect by remember { mutableStateOf(false) }
    var targetLink by remember { mutableStateOf(initialLink?.trim()?.takeIf { it.isNotBlank() }) }
    var isResolvingLocation by remember { mutableStateOf(false) }
    val resolvedNames = remember { mutableStateMapOf<String, String>() }

    val setProgrammaticLocationText: (String) -> Unit = { newText ->
        if (locationTextState.text.toString() != newText) {
            skipNextLocationTextEffect = true
            locationTextState.setTextAndPlaceCursorAtEnd(newText)
        }
    }

    LaunchedEffect(locationSuggestions, locationNames) {
        resolvedNames.putAll(locationNames)

        locationSuggestions.forEach { suggestion ->
            if (resolvedNames[suggestion] != null) return@forEach

            if (
                suggestion.startsWith("http://", ignoreCase = true) ||
                suggestion.startsWith("https://", ignoreCase = true)
            ) {
                val localName = LocationUtils.extractPlaceNameFromLink(suggestion, context)
                if (localName != null) {
                    resolvedNames[suggestion] = LocationUtils.cleanLocationName(localName)
                } else {
                    coroutineScope.launch(Dispatchers.IO) {
                        val name = LocationUtils.resolveUrlLocation(suggestion, context)
                        if (name != null) {
                            resolvedNames[suggestion] = LocationUtils.cleanLocationName(name)
                        }
                    }
                }
            } else {
                resolvedNames[suggestion] = LocationUtils.cleanLocationName(suggestion)
            }
        }
    }

    LaunchedEffect(initialLink) {
        if (!initialLink.isNullOrBlank() && locationTextState.text.isBlank()) {
            val immediate = resolvedNames[initialLink]
                ?: LocationUtils.extractPlaceNameFromLink(initialLink, context)
            if (!immediate.isNullOrBlank()) {
                val clean = LocationUtils.cleanLocationName(immediate)
                setProgrammaticLocationText(clean)
                resolvedNames[initialLink] = clean
            } else if (
                initialLink.startsWith("http://", ignoreCase = true) ||
                initialLink.startsWith("https://", ignoreCase = true)
            ) {
                isResolvingLocation = true
                val resolved = withContext(Dispatchers.IO) {
                    LocationUtils.resolveUrlLocation(initialLink, context)
                }
                isResolvingLocation = false
                if (!resolved.isNullOrBlank()) {
                    val clean = LocationUtils.cleanLocationName(resolved)
                    setProgrammaticLocationText(clean)
                    resolvedNames[initialLink] = clean
                }
            }
        }
    }

    val handleLocationInput: (String, Boolean) -> Unit = { rawInput, updateTextField ->
        val trimmed = rawInput.trim()
        val urlRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
        val urlMatch = urlRegex.find(rawInput)

        if (urlMatch != null) {
            val foundUrl = urlMatch.value
            targetLink = foundUrl

            val immediateName = resolvedNames[foundUrl]
                ?: resolvedNames[trimmed]
                ?: LocationUtils.extractPlaceNameFromLink(rawInput, context)
                ?: LocationUtils.extractPlaceNameFromLink(foundUrl, context)

            if (!immediateName.isNullOrBlank()) {
                val clean = LocationUtils.cleanLocationName(immediateName)
                setProgrammaticLocationText(clean)
                resolvedNames[foundUrl] = clean
                isResolvingLocation = false
            } else {
                setProgrammaticLocationText("")
                isResolvingLocation = true
                coroutineScope.launch(Dispatchers.IO) {
                    val resolved = LocationUtils.resolveUrlLocation(foundUrl, context)
                    withContext(Dispatchers.Main) {
                        isResolvingLocation = false
                        if (!resolved.isNullOrBlank() && LocationUtils.isValidPlaceName(resolved)) {
                            val clean = LocationUtils.cleanLocationName(resolved)
                            setProgrammaticLocationText(clean)
                            resolvedNames[foundUrl] = clean
                        }
                    }
                }
            }
        } else {
            if (updateTextField) {
                setProgrammaticLocationText(rawInput)
            }
            if (targetLink?.startsWith("http", ignoreCase = true) == true) {
                targetLink = null
            }
        }
    }

    LaunchedEffect(locationTextState) {
        snapshotFlow { locationTextState.text.toString() }
            .drop(1)
            .collect { rawInput ->
                if (skipNextLocationTextEffect) {
                    skipNextLocationTextEffect = false
                } else {
                    handleLocationInput(rawInput, false)
                }
            }
    }

    val currentLocationText = locationTextState.text.toString()
    val filteredLocationSuggestions = remember(
        currentLocationText,
        targetLink,
        locationSuggestions,
        resolvedNames.toMap()
    ) {
        val baseList = if (!initialLink.isNullOrBlank()) {
            locationSuggestions.filter { it.trim().trimEnd('/') != initialLink.trim().trimEnd('/') }
        } else {
            locationSuggestions
        }

        if (currentLocationText.isBlank()) {
            baseList
        } else {
            val query = currentLocationText.trim()
            baseList.filter { suggestion ->
                val displayName = resolvedNames[suggestion]
                    ?: LocationUtils.extractPlaceNameFromLink(suggestion, context)
                    ?: LocationUtils.cleanLocationName(suggestion)
                displayName.contains(query, ignoreCase = true) ||
                    suggestion.contains(query, ignoreCase = true)
            }
        }
    }

    // --- Rating State ---
    val coercedInitialRating = initialRating.coerceIn(0, MAX_RATING)
    val ratingTextFieldState = rememberTextFieldState(
        initialText = if (coercedInitialRating > 0) coercedInitialRating.toString() else ""
    )

    val rawRatingText = ratingTextFieldState.text.toString().trim()
    val parsedRatingInput = if (rawRatingText.isEmpty()) 0 else rawRatingText.toIntOrNull()
    val isRatingInputValid = parsedRatingInput != null && parsedRatingInput in 0..MAX_RATING

    var showDiscardDialog by remember { mutableStateOf(false) }

    val hasUnsavedChanges = run {
        val currentName = nameState.text.toString().trim().takeIf { it.isNotBlank() }
        val initialTrimmedName = initialName?.trim()?.takeIf { it.isNotBlank() }
        val currentLocationName = locationTextState.text.toString().trim()
            .takeIf { it.isNotBlank() && LocationUtils.isValidPlaceName(it) }
        val currentLink = targetLink?.trim()?.takeIf { it.isNotBlank() } ?: currentLocationName
        val initialTrimmedLink = initialLink?.trim()?.takeIf { it.isNotBlank() }
        val initialCleanLocation = startingLocationName.trim().takeIf { it.isNotBlank() }
        currentName != initialTrimmedName ||
            currentLocationName != initialCleanLocation ||
            (currentLink ?: "") != (initialTrimmedLink ?: "") ||
            parsedRatingInput != coercedInitialRating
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
        val rating = parsedRatingInput?.coerceIn(0, MAX_RATING)
        if (rating != null) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            focusManager.clearFocus()
            val trimmedName = nameState.text.toString().trim().takeIf { it.isNotBlank() }
            val trimmedLocationName = locationTextState.text.toString().trim()
                .takeIf { it.isNotBlank() && LocationUtils.isValidPlaceName(it) }
            val finalLink = targetLink?.trim()?.takeIf { it.isNotBlank() } ?: trimmedLocationName
            onSave(trimmedName, finalLink ?: "", trimmedLocationName, rating)
        }
    }

    Dialog(
        onDismissRequest = requestDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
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
                    scrollableState = scrollState,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    actions = {
                        TextButton(
                            enabled = isRatingInputValid,
                            onClick = saveAll,
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Text(
                                text = "Save",
                                fontFamily = LocalAppFontFamily.current,
                                fontWeight = FontWeight.SemiBold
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
                    .imePadding()
                    .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Photo name
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Label,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 20.dp)
                            .size(24.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            state = nameState,
                            inputTransformation = InputTransformation.maxLength(MAX_PHOTO_NAME_LENGTH),
                            lineLimits = TextFieldLineLimits.SingleLine,
                            textStyle = LocalTextStyle.current.copy(fontFamily = LocalAppFontFamily.current),
                            label = { Text("Photo name", fontFamily = LocalAppFontFamily.current) },
                            placeholder = { Text("Photo name", fontFamily = LocalAppFontFamily.current) },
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
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (filteredNameSuggestions.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(filteredNameSuggestions, key = { it }) { suggestion ->
                                    AssistChip(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            nameState.setTextAndPlaceCursorAtEnd(suggestion.take(MAX_PHOTO_NAME_LENGTH))
                                        },
                                        label = {
                                            Text(
                                                text = suggestion,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = LocalAppFontFamily.current,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Label,
                                                contentDescription = null,
                                                modifier = Modifier.size(AssistChipDefaults.IconSize)
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Location
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 20.dp)
                            .size(24.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            state = locationTextState,
                            textStyle = LocalTextStyle.current.copy(fontFamily = LocalAppFontFamily.current),
                            label = { Text("Location name or link", fontFamily = LocalAppFontFamily.current) },
                            placeholder = if (isResolvingLocation) {
                                {
                                    Text(
                                        text = "Finding place name...",
                                        fontFamily = LocalAppFontFamily.current
                                    )
                                }
                            } else {
                                null
                            },
                            lineLimits = TextFieldLineLimits.SingleLine,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            trailingIcon = {
                                if (isResolvingLocation) {
                                    CircularWavyProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    IconButton(onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        coroutineScope.launch {
                                            val textToPaste = readClipboardText(context, clipboard)
                                            if (!textToPaste.isNullOrBlank()) {
                                                handleLocationInput(textToPaste, true)
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                                    }
                                }
                            },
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
                                        val displayName = remember(suggestion, resolvedNames[suggestion]) {
                                            resolvedNames[suggestion]
                                                ?: LocationUtils.extractPlaceNameFromLink(suggestion, context)
                                                ?: LocationUtils.cleanLocationName(suggestion)
                                        }
                                        val chipInteractionSource = remember { MutableInteractionSource() }
                                        AssistChip(
                                            interactionSource = chipInteractionSource,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                setProgrammaticLocationText(displayName)
                                                targetLink = suggestion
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
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Place,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(AssistChipDefaults.IconSize)
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Rate photo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_star_rating),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 20.dp)
                            .size(24.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            state = ratingTextFieldState,
                            inputTransformation = InputTransformation {
                                val text = asCharSequence()
                                if (text.length > 1 || !text.all { it.isDigit() }) {
                                    revertAllChanges()
                                }
                            },
                            lineLimits = TextFieldLineLimits.SingleLine,
                            textStyle = LocalTextStyle.current.copy(fontFamily = LocalAppFontFamily.current),
                            label = { Text("Rate photo", fontFamily = LocalAppFontFamily.current) },
                            placeholder = { Text("0–$MAX_RATING", fontFamily = LocalAppFontFamily.current) },
                            isError = !isRatingInputValid,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            onKeyboardAction = {
                                focusManager.clearFocus()
                            },
                            supportingText = {
                                Text(
                                    text = if (!isRatingInputValid) "Enter 0–$MAX_RATING" else "*upto $MAX_RATING",
                                    fontFamily = LocalAppFontFamily.current,
                                    color = if (!isRatingInputValid) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items((0..MAX_RATING).toList(), key = { it }) { ratingOption ->
                                AssistChip(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        ratingTextFieldState.setTextAndPlaceCursorAtEnd(ratingOption.toString())
                                    },
                                    label = {
                                        Text(
                                            text = ratingOption.toString(),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = LocalAppFontFamily.current,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_star_rating),
                                            contentDescription = null,
                                            modifier = Modifier.size(AssistChipDefaults.IconSize)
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
                            fontWeight = FontWeight.SemiBold,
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
                        Text("Discard", fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                            showDiscardDialog = false
                        }
                    ) {
                        Text("Keep editing", fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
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
