package com.android.snippets.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.android.snippets.model.Photo
import com.android.snippets.ui.PhotoCard
import com.android.snippets.viewmodel.SettingsViewModel
import com.android.snippets.viewmodel.SnippetsUiState
import com.android.snippets.viewmodel.SnippetsViewModel

/**
 * Shared animated lazy list of [PhotoCard] search results used in both the collapsed
 * and expanded search states.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchResultsList(
    matchingPhotos: List<Photo>,
    viewModel: SnippetsViewModel,
    uiState: SnippetsUiState,
    settingsViewModel: SettingsViewModel,
    activeCategory: String,
    contentPadding: PaddingValues,
    onNavigateToPhotoHome: (Photo, String) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val focusManager = LocalFocusManager.current
    val itemFadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val itemFadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(matchingPhotos, key = { it.id }) { photo ->
            val isSelected = photo.id in uiState.selectedPhotoIds &&
                (uiState.selectionTab == null || uiState.selectionTab == activeCategory)

            PhotoCard(
                photo = photo,
                isSelected = isSelected,
                userBoxes = uiState.userBoxes,
                locationNameMap = uiState.locationNameMap,
                boxIcons = uiState.boxIcons,
                showFavoriteIcon = activeCategory != "Box 1" && activeCategory != "Favorites",
                tab = activeCategory,
                expandLocationIcon = settingsViewModel.expandLocationIcon,
                expandLabelIcon = settingsViewModel.expandLabelIcon,
                expandCalendarIcon = settingsViewModel.expandCalendarIcon,
                showAddSnippetButton = false,
                isExpanded = false,
                onClick = {
                    if (uiState.isSelectionMode) {
                        viewModel.toggleSelection(photo.id, tab = activeCategory)
                    } else {
                        focusManager.clearFocus()
                        onNavigateToPhotoHome(photo, activeCategory)
                    }
                },
                onLongClick = {
                    if (!uiState.isSelectionMode) {
                        viewModel.toggleSelection(photo.id, tab = activeCategory)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(
                        fadeInSpec = itemFadeInSpec,
                        placementSpec = itemPlacementSpec,
                        fadeOutSpec = itemFadeOutSpec
                    )
            )
        }
    }
}
