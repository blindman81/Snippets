package com.android.snippets.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExpandedFullScreenContainedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberContainedSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.snippets.logic.BoxManager
import com.android.snippets.logic.PhotoSearchHelper
import com.android.snippets.model.Photo
import com.android.snippets.ui.components.FilterPhotoTab
import com.android.snippets.ui.components.FilterPhotosPager
import com.android.snippets.ui.components.M3IconButton
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.components.SelectionFloatingToolbar
import com.android.snippets.ui.components.rememberFilterPhotosData
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.theme.LocalIsDarkTheme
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
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val photoListState = rememberLazyListState()
    val photoNameListState = rememberLazyListState()
    val ratingsListState = rememberLazyListState()
    val locationListState = rememberLazyListState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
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

    val searchBarExpandSpec = remember {
        spring<Float>(dampingRatio = 0.65f, stiffness = 550f)
    }
    val searchBarCollapseSpec = remember {
        spring<Float>(dampingRatio = 0.72f, stiffness = 600f)
    }
    val searchBarState = rememberContainedSearchBarState(
        initialValue = if (viewModel.searchQuery.isNotEmpty()) {
            SearchBarValue.Expanded
        } else {
            SearchBarValue.Collapsed
        },
        animationSpecForExpand = searchBarExpandSpec,
        animationSpecForCollapse = searchBarCollapseSpec
    )
    val searchBarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val searchInputFieldColors = SearchBarDefaults.inputFieldColors(
        focusedContainerColor = searchBarContainerColor,
        unfocusedContainerColor = searchBarContainerColor,
        disabledContainerColor = searchBarContainerColor
    )
    val expandedSearchBarColors = SearchBarDefaults.colors(
        containerColor = SearchBarDefaults.fullScreenContainedSearchBarColor,
        inputFieldColors = searchInputFieldColors
    )
    val searchTextFieldState = rememberTextFieldState(viewModel.searchQuery)
    val expandedSearchFocusRequester = remember { FocusRequester() }
    val expandedSearchInteractionSource = remember { MutableInteractionSource() }
    var wasSearchExpanded by remember { mutableStateOf(viewModel.searchQuery.isNotEmpty()) }
    var suppressAutoKeyboardOnExpand by remember { mutableStateOf(false) }

    val speechRecognizerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spokenText.isNullOrBlank()) {
                searchTextFieldState.setTextAndPlaceCursorAtEnd(spokenText)
                viewModel.searchQuery = spokenText
                if (searchBarState.currentValue != SearchBarValue.Expanded) {
                    suppressAutoKeyboardOnExpand = true
                    scope.launch { searchBarState.animateToExpanded() }
                } else {
                    focusManager.clearFocus()
                }
            }
        }
    }

    val launchVoiceSearch = {
        if (searchBarState.currentValue != SearchBarValue.Expanded) {
            suppressAutoKeyboardOnExpand = true
            scope.launch { searchBarState.animateToExpanded() }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
        }
        try {
            focusManager.clearFocus()
            speechRecognizerLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Voice search is not available on this device", Toast.LENGTH_SHORT).show()
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            launchVoiceSearch()
        } else {
            Toast.makeText(context, "Microphone permission is required for voice search", Toast.LENGTH_SHORT).show()
        }
    }

    val onVoiceSearchClick = {
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            launchVoiceSearch()
        } else {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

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

    val expandedSearchInputField: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(searchBarContainerColor),
            propagateMinConstraints = true
        ) {
            SearchBarDefaults.InputField(
                textFieldState = searchTextFieldState,
                searchBarState = searchBarState,
                onSearch = { focusManager.clearFocus() },
                placeholder = searchPlaceholder,
                leadingIcon = {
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
                },
                trailingIcon = searchTrailingIcon,
                colors = searchInputFieldColors,
                modifier = Modifier
                    .focusRequester(expandedSearchFocusRequester)
                    .graphicsLayer {
                        alpha = ((searchBarState.progress - 0.5f) / 0.5f).coerceIn(0f, 1f)
                    },
                interactionSource = expandedSearchInteractionSource
            )
        }
    }

    val isSearchExpanded = searchBarState.currentValue == SearchBarValue.Expanded ||
        searchBarState.targetValue == SearchBarValue.Expanded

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
    val activeListState = when {
        isSearching && !isSearchExpanded && !wasSearchExpanded -> photoListState
        selectedSearchTab == 0 -> listState
        selectedSearchTab == 1 -> ratingsListState
        selectedSearchTab == 2 -> locationListState
        else -> photoNameListState
    }
    val isScrolled by remember(activeListState, scrollBehavior) {
        derivedStateOf {
            activeListState.canScrollBackward ||
                scrollBehavior.state.overlappedFraction > 0.01f
        }
    }
    val topBarContainerColor by animateColorAsState(
        targetValue = if (isScrolled) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "search_app_bar_container_color"
    )
    val filterPhotosData = rememberFilterPhotosData(
        photos = uiState.photos,
        activeCategory = activeCategory,
        boxIcons = uiState.boxIcons,
        locationNameMap = uiState.locationNameMap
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
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SmallFlexibleAppBar(
                        title = "Search",
                        subtitle = activeBoxName,
                        subtitleFontWeight = FontWeight.Normal,
                        scrollBehavior = scrollBehavior,
                        scrollableState = activeListState,
                        actions = {
                            SearchBar(
                                state = searchBarState,
                                inputField = {
                                    Box(
                                        modifier = Modifier.height(56.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        M3IconButton(
                                            onClick = {
                                                scope.launch { searchBarState.animateToExpanded() }
                                            },
                                            icon = Icons.Rounded.Search,
                                            contentDescription = "Search",
                                            tooltip = "Search"
                                        )
                                    }
                                },
                                shape = RectangleShape,
                                colors = SearchBarDefaults.colors(containerColor = Color.Transparent),
                                tonalElevation = 0.dp,
                                shadowElevation = 0.dp
                            )
                        }
                    )
                    val baseMotionScheme = MaterialTheme.motionScheme
                    val tabIndicatorMotionScheme = remember(baseMotionScheme) {
                        object : MotionScheme by baseMotionScheme {
                            override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
                                baseMotionScheme.fastSpatialSpec()
                        }
                    }
                    MaterialTheme(motionScheme = tabIndicatorMotionScheme) {
                        SecondaryTabRow(
                            selectedTabIndex = selectedSearchTab,
                            containerColor = topBarContainerColor,
                            contentColor = MaterialTheme.colorScheme.primary,
                            divider = {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        ) {
                            searchTabs.forEachIndexed { index, tab ->
                                Tab(
                                    selected = selectedSearchTab == index,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        if (selectedSearchTab != index) {
                                            suppressNextTabHaptic = true
                                        }
                                        scope.launch { pagerState.animateScrollToPage(index) }
                                    },
                                    text = {
                                        Text(
                                            text = tab.label,
                                            fontFamily = LocalAppFontFamily.current,
                                            fontWeight = if (selectedSearchTab == index) {
                                                FontWeight.SemiBold
                                            } else {
                                                FontWeight.Normal
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            val contentTopPadding = innerPadding.calculateTopPadding()
            if (isSearching && !isSearchExpanded && !wasSearchExpanded) {
                val itemFadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
                val itemFadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

                LazyColumn(
                    state = photoListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = contentTopPadding + 4.dp,
                        bottom = bottomPadding + 16.dp
                    ),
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

        ExpandedFullScreenContainedSearchBar(
            state = searchBarState,
            inputField = expandedSearchInputField,
            colors = expandedSearchBarColors,
            windowInsets = {
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            }
        ) {
            val dialogView = LocalView.current
            val dialogFocusManager = LocalFocusManager.current
            val dialogKeyboardController = LocalSoftwareKeyboardController.current
            val isDark = LocalIsDarkTheme.current
            LaunchedEffect(isSearchExpanded, expandSearchBarTrigger) {
                if (isSearchExpanded) {
                    if (suppressAutoKeyboardOnExpand) {
                        suppressAutoKeyboardOnExpand = false
                        withFrameNanos { }
                        dialogFocusManager.clearFocus(force = true)
                        dialogKeyboardController?.hide()
                    } else {
                        // The full-screen search dialog can take a few frames to attach its field.
                        var fieldFocused = false
                        repeat(3) {
                            if (!fieldFocused) {
                                withFrameNanos { }
                                fieldFocused = try {
                                    expandedSearchFocusRequester.requestFocus()
                                } catch (_: Exception) {
                                    false
                                }
                            }
                        }
                        if (fieldFocused) {
                            // Show the IME after Compose has applied the focus change.
                            withFrameNanos { }
                            dialogKeyboardController?.show()
                        }
                    }
                }
            }
            LaunchedEffect(expandedSearchInteractionSource) {
                expandedSearchInteractionSource.interactions.collect { interaction ->
                    if (interaction is PressInteraction.Press && isSearchExpanded) {
                        expandedSearchFocusRequester.requestFocus()
                        withFrameNanos { }
                        dialogKeyboardController?.show()
                    }
                }
            }
            LaunchedEffect(dialogView, isDark) {
                val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
                if (dialogWindow != null) {
                    WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        dialogWindow.isNavigationBarContrastEnforced = false
                    }
                    @Suppress("DEPRECATION")
                    dialogWindow.navigationBarColor = android.graphics.Color.TRANSPARENT
                    val controller = WindowCompat.getInsetsController(dialogWindow, dialogWindow.decorView)
                    controller.isAppearanceLightStatusBars = !isDark
                    controller.isAppearanceLightNavigationBars = !isDark
                }
            }

            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            if (isSearching) {
                val itemFadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
                val itemFadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                val listBottomPadding = navBarBottom + if (uiState.isSelectionMode) 96.dp else 16.dp

                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = listBottomPadding),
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
