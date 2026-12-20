package com.android.snippets.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberContainedSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.snippets.logic.BoxManager
import com.android.snippets.logic.PhotoSearchHelper
import com.android.snippets.model.Photo
import com.android.snippets.ui.components.FilterPhotoTab
import com.android.snippets.ui.components.FilterPhotosPager
import com.android.snippets.ui.components.SearchContainedLayout
import com.android.snippets.ui.components.SearchResultsList
import com.android.snippets.ui.components.SearchTopBar
import com.android.snippets.ui.components.SelectionFloatingToolbar
import com.android.snippets.ui.components.rememberFilterPhotosData
import com.android.snippets.ui.components.rememberVoiceSearchLauncher
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.Motion
import com.android.snippets.viewmodel.SettingsViewModel
import com.android.snippets.viewmodel.SnippetsViewModel
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchScreen(
    viewModel: SnippetsViewModel,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    category: String = "Box",
    bottomPadding: Dp = 0.dp,
    expandSearchBarTrigger: Int = 0,
    onExpandedChange: (Boolean) -> Unit = {},
    onNavigateToPhotoHome: (Photo, String) -> Unit = { photo, tab ->
        viewModel.openDetail(photo.id, tab = tab)
    }
) {
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val photoListState = rememberLazyStaggeredGridState()
    val photoNameListState = rememberLazyListState()
    val ratingsListState = rememberLazyListState()
    val locationListState = rememberLazyListState()
    val searchTabs = FilterPhotoTab.entries
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { searchTabs.size })
    val selectedSearchTab = pagerState.currentPage
    var isFirstSearchTabLoad by remember { mutableStateOf(true) }
    var suppressNextTabHaptic by remember { mutableStateOf(false) }

    LaunchedEffect(selectedSearchTab) {
        if (isFirstSearchTabLoad) {
            isFirstSearchTabLoad = false
        } else if (suppressNextTabHaptic) {
            suppressNextTabHaptic = false
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    val searchBarState = rememberContainedSearchBarState(
        initialValue = if (viewModel.searchQuery.isNotEmpty()) {
            SearchBarValue.Expanded
        } else {
            SearchBarValue.Collapsed
        }
    )
    val searchBarColors = SearchBarDefaults.containedColors(state = searchBarState)
    val searchTextFieldState = rememberTextFieldState(viewModel.searchQuery)
    var wasSearchExpanded by remember { mutableStateOf(viewModel.searchQuery.isNotEmpty()) }
    var suppressAutoKeyboardOnExpand by remember { mutableStateOf(viewModel.searchQuery.isNotEmpty()) }

    val onVoiceSearchClick = rememberVoiceSearchLauncher(
        onBeforeLaunch = {
            if (searchBarState.currentValue != SearchBarValue.Expanded) {
                suppressAutoKeyboardOnExpand = true
                scope.launch { searchBarState.animateToExpanded() }
            }
        },
        onResult = { spokenText ->
            searchTextFieldState.setTextAndPlaceCursorAtEnd(spokenText)
            viewModel.searchQuery = spokenText
            if (searchBarState.currentValue != SearchBarValue.Expanded) {
                suppressAutoKeyboardOnExpand = true
                scope.launch { searchBarState.animateToExpanded() }
            } else {
                focusManager.clearFocus()
            }
        }
    )

    val searchTrailingIcon: @Composable () -> Unit = {
        if (searchTextFieldState.text.isNotEmpty()) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    searchTextFieldState.clearText()
                    viewModel.searchQuery = ""
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear"
                )
            }
        } else {
            IconButton(onClick = onVoiceSearchClick) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = "Voice search"
                )
            }
        }
    }

    val activeCategory = uiState.filteringCategory ?: category
    val activeBoxName = BoxManager.getBoxDisplayName(
        box = activeCategory,
        userBoxes = uiState.userBoxes,
        boxNames = uiState.boxNames
    )
    val searchPlaceholder: @Composable () -> Unit = {
        Text(
            text = "Search $activeBoxName",
            fontFamily = LocalAppFontFamily.current,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

    val isSearchExpanded = searchBarState.currentValue == SearchBarValue.Expanded ||
        searchBarState.targetValue == SearchBarValue.Expanded

    val searchInputField: @Composable (Modifier, MutableInteractionSource?) -> Unit =
        { inputModifier, interactionSource ->
            SearchBarDefaults.InputField(
                textFieldState = searchTextFieldState,
                searchBarState = searchBarState,
                onSearch = { focusManager.clearFocus() },
                placeholder = searchPlaceholder,
                leadingIcon = {
                    if (isSearchExpanded) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                focusManager.clearFocus()
                                searchTextFieldState.clearText()
                                viewModel.searchQuery = ""
                                scope.launch { searchBarState.animateToCollapsed() }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search"
                        )
                    }
                },
                trailingIcon = searchTrailingIcon,
                colors = searchBarColors.inputFieldColors,
                modifier = inputModifier.fillMaxWidth(),
                interactionSource = interactionSource
            )
        }

    LaunchedEffect(isSearchExpanded) {
        onExpandedChange(isSearchExpanded)
    }

    LaunchedEffect(searchBarState.currentValue, searchBarState.targetValue) {
        if (isSearchExpanded) {
            wasSearchExpanded = true
        } else if (wasSearchExpanded && searchBarState.currentValue == SearchBarValue.Collapsed) {
            wasSearchExpanded = false
            searchTextFieldState.clearText()
            viewModel.searchQuery = ""
        }
    }

    LaunchedEffect(searchTextFieldState) {
        snapshotFlow { searchTextFieldState.text.toString() }.collect { newText ->
            if (viewModel.searchQuery != newText) {
                viewModel.searchQuery = newText
            }
        }
    }
    LaunchedEffect(viewModel.searchQuery) {
        if (searchTextFieldState.text.toString() != viewModel.searchQuery) {
            searchTextFieldState.setTextAndPlaceCursorAtEnd(viewModel.searchQuery)
        }
    }
    LaunchedEffect(expandSearchBarTrigger) {
        if (expandSearchBarTrigger > 0) {
            searchBarState.animateToExpanded()
        }
    }

    val isSearching = searchTextFieldState.text.isNotEmpty()
    val filterPhotosData = rememberFilterPhotosData(
        photos = uiState.photos,
        activeCategory = activeCategory,
        boxIcons = uiState.boxIcons
    )
    val onFilterChipClick: (String) -> Unit = { query ->
        suppressAutoKeyboardOnExpand = true
        searchTextFieldState.setTextAndPlaceCursorAtEnd(query)
        viewModel.searchQuery = query
        scope.launch { searchBarState.animateToExpanded() }
    }

    PredictiveBackHandler(enabled = !isSearchExpanded && isSearching) { progress ->
        try {
            progress.collect { }
            focusManager.clearFocus()
            searchTextFieldState.clearText()
            viewModel.searchQuery = ""
        } catch (_: CancellationException) {}
    }

    val matchingPhotos = remember(
        isSearching,
        uiState.photos,
        uiState.searchQuery,
        uiState.selectedFilterSnippets,
        uiState.photoSortType,
        activeCategory,
        uiState.boxIcons
    ) {
        if (!isSearching) {
            emptyList()
        } else {
            uiState.getFilteredPhotosForTab(activeCategory).filter { photo ->
                PhotoSearchHelper.matchesTab(photo, activeCategory, uiState.boxIcons)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                SearchTopBar(
                    searchBarState = searchBarState,
                    searchBarColors = searchBarColors,
                    searchInputField = searchInputField,
                    searchTabs = searchTabs,
                    selectedSearchTab = selectedSearchTab,
                    onTabSelected = { index ->
                        if (selectedSearchTab != index) {
                            suppressNextTabHaptic = true
                        }
                        scope.launch { pagerState.animateScrollToPage(index) }
                    }
                )
            }
        ) { innerPadding ->
            val contentTopPadding = innerPadding.calculateTopPadding()
            if (isSearching && !isSearchExpanded && !wasSearchExpanded) {
                SearchResultsList(
                    matchingPhotos = matchingPhotos,
                    viewModel = viewModel,
                    uiState = uiState,
                    settingsViewModel = settingsViewModel,
                    activeCategory = activeCategory,
                    contentPadding = PaddingValues(
                        top = contentTopPadding + 4.dp,
                        bottom = bottomPadding + 16.dp
                    ),
                    onNavigateToPhotoHome = onNavigateToPhotoHome,
                    listState = photoListState
                )
            } else {
                FilterPhotosPager(
                    pagerState = pagerState,
                    viewModel = viewModel,
                    uiState = uiState,
                    filterData = filterPhotosData,
                    snippetsListState = listState,
                    ratingsListState = ratingsListState,
                    locationListState = locationListState,
                    photoNameListState = photoNameListState,
                    topPadding = contentTopPadding,
                    bottomPadding = bottomPadding,
                    onChipClick = onFilterChipClick
                )
            }
        }

        SearchContainedLayout(
            searchBarState = searchBarState,
            searchBarColors = searchBarColors,
            searchInputField = searchInputField,
            isSearchExpanded = isSearchExpanded,
            expandSearchBarTrigger = expandSearchBarTrigger,
            suppressAutoKeyboardOnExpand = suppressAutoKeyboardOnExpand,
            onSuppressAutoKeyboardConsumed = { suppressAutoKeyboardOnExpand = false }
        ) {
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            if (isSearching) {
                val listBottomPadding = navBarBottom + if (uiState.isSelectionMode) 96.dp else 16.dp
                Box(modifier = Modifier.fillMaxSize()) {
                    SearchResultsList(
                        matchingPhotos = matchingPhotos,
                        viewModel = viewModel,
                        uiState = uiState,
                        settingsViewModel = settingsViewModel,
                        activeCategory = activeCategory,
                        contentPadding = PaddingValues(bottom = listBottomPadding),
                        onNavigateToPhotoHome = onNavigateToPhotoHome
                    )

                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.isSelectionMode,
                        enter = Motion.slideUpEnter(),
                        exit = Motion.slideDownExit(),
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(26f)
                    ) {
                        SelectionFloatingToolbar(
                            viewModel = viewModel,
                            onDeleteClick = { viewModel.showBulkDeleteModal = true },
                            bottomPadding = navBarBottom + 16.dp,
                            uiState = uiState
                        )
                    }
                }
            }
        }
    }
}
