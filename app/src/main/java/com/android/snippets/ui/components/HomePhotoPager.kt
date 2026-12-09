package com.android.snippets.ui.components

import com.android.snippets.logic.PhotoSearchHelper
import com.android.snippets.ui.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.android.snippets.model.Photo
import com.android.snippets.ui.theme.LocalIsDarkTheme
import com.android.snippets.ui.util.rememberSpringHorizontalOverscrollEffect
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.PhotoSortType
import com.android.snippets.viewmodel.SnippetsViewModel
import com.android.snippets.viewmodel.SnippetsUiState
import com.android.snippets.viewmodel.SettingsViewModel
import androidx.hilt.navigation.compose.hiltViewModel

private const val RECENT_ADD_SNIPPET_PHOTO_LIMIT = 5

/**
 * Returns the IDs of up to [limit] photos with the most recent [Photo.date].
 */
private fun topRecentPhotoIdsByDate(photos: List<Photo>, limit: Int): Set<String> {
    if (limit <= 0 || photos.isEmpty()) return emptySet()
    if (photos.size <= limit) return photos.mapTo(HashSet(photos.size)) { it.id }

    val minHeap = java.util.PriorityQueue<Photo>(limit + 1, compareBy<Photo> { it.date })
    for (photo in photos) {
        if (minHeap.size < limit) {
            minHeap.add(photo)
        } else {
            val oldestInTop = minHeap.peek()
            if (oldestInTop != null && photo.date > oldestInTop.date) {
                minHeap.poll()
                minHeap.add(photo)
            }
        }
    }
    return minHeap.mapTo(HashSet(minHeap.size)) { it.id }
}

@Composable
fun HomePhotoPager(
    pagerState: PagerState,
    pageTabs: List<String>,
    flatPhotosRaw: List<Photo>,
    uiState: SnippetsUiState,
    viewModel: SnippetsViewModel,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    listStates: MutableMap<String, LazyStaggeredGridState>,
    topGridPadding: Dp = 0.dp,
    bottomGridPadding: Dp = 140.dp,
    statusBarTop: Dp = 0.dp,
    showAddModal: Boolean,
    modalPhotoId: String?,
    onPhotoClick: (Photo) -> Unit,
    onPhotoLongClick: (Photo) -> Unit,
    onAddSnippet: (Photo) -> Unit,
    onEditPhoto: (Photo) -> Unit,
    onViewSnippets: (Photo) -> Unit,
    onDeletePhoto: (Photo) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val showAddSnippetSetting = settingsViewModel.showAddSnippetButton
    val recentPhotoIdsForAddSnippet = remember(showAddSnippetSetting, uiState.photos) {
        if (!showAddSnippetSetting || uiState.photos.isEmpty()) {
            emptySet()
        } else {
            topRecentPhotoIdsByDate(uiState.photos, RECENT_ADD_SNIPPET_PHOTO_LIMIT)
        }
    }

    val pageOverscrollEffect = rememberSpringHorizontalOverscrollEffect(pagerState = pagerState)

    HorizontalPager(
        state = pagerState,
        key = { page -> pageTabs.getOrNull(page) ?: page },
        beyondViewportPageCount = 1,
        overscrollEffect = pageOverscrollEffect,
        modifier = modifier.fillMaxSize(),
        pageSpacing = 16.dp
    ) { page ->
        val tabForPage = pageTabs.getOrNull(page) ?: "Box"
        val isBoxTab = tabForPage == "Box" || tabForPage == "Home"
        val tabSortType = if (isBoxTab) uiState.photoSortType else uiState.boxPhotoSortTypes[tabForPage] ?: PhotoSortType.DateNewest
        val pageFilteredPhotos = remember(flatPhotosRaw, tabForPage, tabSortType, uiState.boxIcons) {
            val filtered = if (isBoxTab) {
                flatPhotosRaw
            } else {
                flatPhotosRaw.filter { photo ->
                    PhotoSearchHelper.matchesTab(photo, tabForPage, uiState.boxIcons)
                }
            }
            val effectiveRawSort = uiState.currentSearchSortType ?: uiState.photoSortType
            if (isBoxTab && tabSortType == effectiveRawSort) {
                filtered
            } else {
                viewModel.sortPhotos(filtered, tabSortType)
            }
        }

        val effectiveTopPadding = topGridPadding

        if (pageFilteredPhotos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = effectiveTopPadding, bottom = bottomGridPadding),
                contentAlignment = Alignment.Center
            ) {
                when (tabForPage) {
                    "Box 1", "Favorites" -> EmptyBox1State()
                    "Box", "Home" -> EmptyHomeState()
                    else -> {
                        if (!uiState.isSearching) {
                            EmptyBoxState()
                        }
                    }
                }
            }
        } else {
            val pageListState = listStates[tabForPage] ?: listStates.getOrPut(tabForPage) { LazyStaggeredGridState() }
            val gridOverscrollEffect = rememberSpringVerticalOverscrollEffect(pageListState)

            LaunchedEffect(viewModel.selectedFilterSnippets, uiState.searchQuery) {
                pageListState.scrollToItem(0)
            }

            val isDark = LocalIsDarkTheme.current

            val itemFadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
            val itemFadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

            Box(modifier = Modifier.fillMaxSize()) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(1),
                    state = pageListState,
                    overscrollEffect = gridOverscrollEffect,
                    cacheWindow = LazyLayoutCacheWindow(ahead = 320.dp, behind = 160.dp, isNonScrollCachingEnabled = true),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 0.dp,
                        end = 0.dp,
                        top = effectiveTopPadding,
                        bottom = bottomGridPadding
                    ),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalItemSpacing = 4.dp
                ) {
                    itemsIndexed(
                        items = pageFilteredPhotos,
                        key = { _, photo -> photo.id },
                        contentType = { _, _ -> "card" }
                    ) { _, photo ->
                        val isSelected = photo.id in uiState.selectedPhotoIds &&
                            (uiState.selectionTab == null || uiState.selectionTab == tabForPage)

                        PhotoCard(
                            photo = photo,
                            isSelected = isSelected,
                            userBoxes = uiState.userBoxes,
                            locationNameMap = uiState.locationNameMap,
                            boxIcons = uiState.boxIcons,
                            showFavoriteIcon = tabForPage != "Box 1" && tabForPage != "Favorites",
                            tab = tabForPage,
                            expandLocationIcon = settingsViewModel.expandLocationIcon,
                            expandLabelIcon = settingsViewModel.expandLabelIcon,
                            expandCalendarIcon = settingsViewModel.expandCalendarIcon,
                            showAddSnippetButton = showAddSnippetSetting && photo.id in recentPhotoIdsForAddSnippet,
                            isExpanded = uiState.activePhotoId == photo.id &&
                                (uiState.activePhotoTab == null || uiState.activePhotoTab == tabForPage),
                            onClick = { onPhotoClick(photo) },
                            onLongClick = { onPhotoLongClick(photo) },
                            onAddSnippet = { onAddSnippet(photo) },
                            onDownload = {
                                viewModel.downloadPhotoCard(
                                    context,
                                    photo,
                                    isDark,
                                    if (isDark) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                                )
                            },
                            onShare = {
                                viewModel.sharePhotoCard(
                                    context,
                                    photo,
                                    isDark,
                                    if (isDark) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                                )
                            },
                            onToggleFavorite = {
                                viewModel.toggleFavorite(photo.id)
                            },
                            onEditPhoto = { onEditPhoto(photo) },
                            onViewSnippets = { onViewSnippets(photo) },
                            onDeletePhoto = { onDeletePhoto(photo) },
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

                Scrollbar(
                    state = pageListState,
                    totalItemsCount = pageFilteredPhotos.size,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(
                            top = effectiveTopPadding + 4.dp,
                            bottom = bottomGridPadding + 4.dp,
                            end = 2.dp
                        )
                        .fillMaxHeight()
                )
            }
        }
    }
}
