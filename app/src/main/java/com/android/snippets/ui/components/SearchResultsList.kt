package com.android.snippets.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.android.snippets.model.Photo
import com.android.snippets.ui.PhotoCard
import com.android.snippets.ui.util.LocalWindowSizeClass
import com.android.snippets.ui.util.feedColumnCount
import com.android.snippets.viewmodel.SettingsViewModel
import com.android.snippets.viewmodel.SnippetsUiState
import com.android.snippets.viewmodel.SnippetsViewModel

/**
 * Shared animated adaptive staggered grid of [PhotoCard] search results used in both the
 * collapsed and expanded search states.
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
    listState: LazyStaggeredGridState = rememberLazyStaggeredGridState()
) {
    val focusManager = LocalFocusManager.current
    val layoutDirection = LocalLayoutDirection.current
    val itemFadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val itemFadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    val columnCount = LocalWindowSizeClass.current.feedColumnCount
    val isMultiColumn = columnCount > 1
    val cardHorizontalPadding = if (isMultiColumn) 0.dp else 16.dp
    val gridContentPadding = if (isMultiColumn) {
        PaddingValues(
            start = contentPadding.calculateStartPadding(layoutDirection) + 16.dp,
            end = contentPadding.calculateEndPadding(layoutDirection) + 16.dp,
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding()
        )
    } else {
        contentPadding
    }

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(columnCount),
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = gridContentPadding,
        horizontalArrangement = Arrangement.spacedBy(if (isMultiColumn) 12.dp else 4.dp),
        verticalItemSpacing = if (isMultiColumn) 8.dp else 4.dp
    ) {
        items(matchingPhotos, key = { it.id }) { photo ->
            val isSelected = photo.id in uiState.selectedPhotoIds &&
                (uiState.selectionTab == null || uiState.selectionTab == activeCategory)

            PhotoCard(
                photo = photo,
                isSelected = isSelected,
                userBoxes = uiState.userBoxes,
                boxIcons = uiState.boxIcons,
                tab = activeCategory,
                expandLocationIcon = settingsViewModel.expandLocationIcon,
                expandLabelIcon = settingsViewModel.expandLabelIcon,
                expandCalendarIcon = settingsViewModel.expandCalendarIcon,
                alwaysShowCardBadges = settingsViewModel.alwaysShowCardBadges,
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
                horizontalPadding = cardHorizontalPadding,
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
