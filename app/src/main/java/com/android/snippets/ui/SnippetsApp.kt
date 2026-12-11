package com.android.snippets.ui

import android.content.Intent
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.android.snippets.logic.BoxManager
import com.android.snippets.logic.MemoryManager
import com.android.snippets.ui.components.AppTab
import com.android.snippets.ui.components.BusyOverlay
import com.android.snippets.ui.components.DeleteConfirmationDialog
import com.android.snippets.ui.components.HomeModalsHost
import com.android.snippets.ui.components.SelectionFloatingToolbar
import com.android.snippets.ui.components.SnippetsNavigationBar
import com.android.snippets.ui.components.SnippetsSnackbarEffect
import com.android.snippets.ui.components.SnippetsSnackbarHost
import com.android.snippets.ui.components.modals.RequestTileServiceDialog
import com.android.snippets.ui.util.Motion
import com.android.snippets.viewmodel.MemoryViewModel
import com.android.snippets.viewmodel.SettingsViewModel
import com.android.snippets.viewmodel.SnippetsViewModel
import kotlin.coroutines.cancellation.CancellationException

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun SnippetsApp(
    viewModel: SnippetsViewModel,
    windowSizeClass: WindowSizeClass,
    memoryViewModel: MemoryViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current

    var currentAppTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var shouldFocusSearchOnOpen by remember { mutableStateOf(true) }
    var expandSearchBarTrigger by remember { mutableIntStateOf(0) }
    var pendingScrollToPhotoId by remember { mutableStateOf<String?>(null) }
    var skipNextTabTransition by remember { mutableStateOf(false) }
    var pendingBoxForPicker by remember { mutableStateOf<String?>(null) }

    var deletingBox by remember { mutableStateOf<String?>(null) }
    var namingBox by remember { mutableStateOf<String?>(null) }

    var isPhotoCardExpanded by remember { mutableStateOf(false) }
    var isNavBarHiddenByScroll by remember { mutableStateOf(false) }
    var isHomePopupActive by remember { mutableStateOf(false) }
    var isSearchTabExpanded by remember { mutableStateOf(false) }

    val homeListStates = remember { mutableStateMapOf<String, LazyStaggeredGridState>() }
    val homeTabRowScrollState = rememberScrollState()
    val selectionToolbarScrollBehavior = FloatingToolbarDefaults.exitAlwaysScrollBehavior(
        exitDirection = FloatingToolbarExitDirection.Bottom
    )

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val pendingBox = pendingBoxForPicker
            if (pendingBox != null && pendingBox != "Box" && pendingBox != "Home" && pendingBox != "Box 1" && pendingBox != "Favorites") {
                viewModel.addPhotosToBox(uris, pendingBox)
            } else {
                viewModel.addPhotos(uris, isFavorite = uiState.pendingFavoriteIntent || pendingBox == "Box 1" || pendingBox == "Favorites")
            }
            pendingBoxForPicker = null
        }
    }

    val onAddPhotosForBox = remember(viewModel, photoPickerLauncher) {
        { tab: String ->
            when (tab) {
                "Box", "Home" -> {
                    viewModel.pendingFavoriteIntent = false
                    pendingBoxForPicker = null
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                "Box 1", "Favorites" -> viewModel.startBoxAssignment("Box 1")
                else -> viewModel.startBoxAssignment(tab)
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val showLoadingOverlay = uiState.isInitialLoading || uiState.isAddingPhotos || uiState.isBusy || uiState.isCuratingMemories

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, uiState.isInitialLoading) {
        if (!uiState.isInitialLoading) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.notifyIfCurrentCyclePending()
                while (true) {
                    val now = System.currentTimeMillis()
                    val nextCycleMs = MemoryManager.getNextCycleStart(now)
                    val waitMs = (nextCycleMs - now).coerceAtLeast(100L)
                    kotlinx.coroutines.delay(waitMs)
                    viewModel.onCycleBoundaryReached(nextCycleMs)
                }
            }
        }
    }

    SnippetsSnackbarEffect(
        viewModel = viewModel,
        snackbarHostState = snackbarHostState
    )

    LaunchedEffect(uiState.pendingAddPhotoIntentToken) {
        if (uiState.pendingAddPhotoIntentToken != 0L) {
            currentAppTab = AppTab.HOME
            viewModel.pendingFavoriteIntent = false
            pendingBoxForPicker = null
            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            viewModel.pendingAddPhotoIntentToken = 0L
        }
    }

    LaunchedEffect(uiState.pendingSearchIntentToken) {
        if (uiState.pendingSearchIntentToken != 0L) {
            if (currentAppTab != AppTab.SEARCH) {
                skipNextTabTransition = true
                currentAppTab = AppTab.SEARCH
            }
            expandSearchBarTrigger++
            viewModel.pendingSearchIntentToken = 0L
        }
    }

    LaunchedEffect(currentAppTab) {
        skipNextTabTransition = false
        if (currentAppTab != AppTab.HOME) {
            isSearchOpen = false
            isNavBarHiddenByScroll = false
            focusManager.clearFocus()
        }
        if (currentAppTab != AppTab.SEARCH) {
            expandSearchBarTrigger = 0
        }
    }

    LaunchedEffect(currentAppTab, uiState.homeCurrentTab) {
        if (currentAppTab == AppTab.SEARCH) {
            viewModel.filteringCategory = uiState.homeCurrentTab
        }
    }

    LaunchedEffect(uiState.isSelectionMode, isSearchOpen) {
        if (uiState.isSelectionMode && currentAppTab != AppTab.HOME && currentAppTab != AppTab.SEARCH) {
            currentAppTab = AppTab.HOME
        }
        selectionToolbarScrollBehavior.state.offset = 0f
    }

    PredictiveBackHandler(enabled = deletingBox != null) { progress ->
        try {
            progress.collect { }
            deletingBox = null
        } catch (_: CancellationException) {}
    }

    PredictiveBackHandler(enabled = namingBox != null) { progress ->
        try {
            progress.collect { }
            namingBox = null
        } catch (_: CancellationException) {}
    }

    PredictiveBackHandler(
        enabled = currentAppTab != AppTab.HOME &&
            deletingBox == null &&
            namingBox == null &&
            !uiState.showBulkDeleteModal &&
            !uiState.showRequestTileDialog
    ) { progress ->
        try {
            progress.collect { }
            currentAppTab = AppTab.HOME
        } catch (_: CancellationException) {}
    }

    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottomInset = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    var navBarHeightPx by remember { mutableIntStateOf(0) }
    val measuredNavBarHeightDp = if (navBarHeightPx > 0) {
        with(density) { navBarHeightPx.toDp() }
    } else {
        64.dp + navBarBottomInset
    }

    val isAnyRootModalActive = uiState.showBulkDeleteModal ||
        uiState.showRequestTileDialog ||
        deletingBox != null ||
        namingBox != null
    val isAnyPopupActive = isHomePopupActive || isAnyRootModalActive

    val showNavigationBar = !uiState.isSelectionMode &&
        !(currentAppTab == AppTab.SEARCH && isSearchTabExpanded) && (
        currentAppTab != AppTab.HOME ||
            (!isPhotoCardExpanded &&
                (!settingsViewModel.hideNavigationBarOnScroll ||
                    !isNavBarHiddenByScroll ||
                    isSearchOpen ||
                    uiState.searchQuery.isNotEmpty() ||
                    isAnyPopupActive))
        )

    val navBarTopOffsetTarget = if (showNavigationBar) measuredNavBarHeightDp else navBarBottomInset
    val animatedNavBarTopOffset by animateDpAsState(
        targetValue = navBarTopOffsetTarget,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "nav_bar_top_offset"
    )
    val selectionToolbarBottomPadding = maxOf(navBarBottomInset, imeBottomInset) + 16.dp
    val homeBottomGridPadding = animatedNavBarTopOffset + if (!uiState.isSelectionMode) 112.dp else 96.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
                val appTabFadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                val appTabEnterSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
                val appTabExitSpatialSpec = MaterialTheme.motionScheme.fastEffectsSpec<androidx.compose.ui.unit.IntOffset>()
                AnimatedContent(
                    targetState = currentAppTab,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (skipNextTabTransition) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                            (slideInHorizontally(
                                initialOffsetX = { width -> direction * width / 5 },
                                animationSpec = appTabEnterSpatialSpec
                            ) + fadeIn(
                                animationSpec = appTabFadeSpec
                            )) togetherWith (slideOutHorizontally(
                                targetOffsetX = { width -> -direction * width / 5 },
                                animationSpec = appTabExitSpatialSpec
                            ) + fadeOut(
                                animationSpec = appTabFadeSpec
                            ))
                        }
                    },
                    label = "app_tab_content"
                ) { tab ->
                    when (tab) {
                        AppTab.HOME -> {
                            HomeScreen(
                                viewModel = viewModel,
                                settingsViewModel = settingsViewModel,
                                listStates = homeListStates,
                                tabRowScrollState = homeTabRowScrollState,
                                isSearchOpen = isSearchOpen,
                                onSearchOpenChange = { open ->
                                    if (open) {
                                        shouldFocusSearchOnOpen = true
                                    }
                                    isSearchOpen = open
                                },
                                autoFocusSearch = shouldFocusSearchOnOpen,
                                bottomGridPadding = homeBottomGridPadding,
                                isActiveTab = currentAppTab == AppTab.HOME,
                                pendingScrollToPhotoId = pendingScrollToPhotoId,
                                onScrollToPhotoHandled = { pendingScrollToPhotoId = null },
                                selectionToolbarScrollBehavior = selectionToolbarScrollBehavior,
                                onChromeStateChange = { photoExpanded, hiddenByScroll, popupActive ->
                                    isPhotoCardExpanded = photoExpanded
                                    isNavBarHiddenByScroll = hiddenByScroll
                                    isHomePopupActive = popupActive
                                }
                            )
                        }
                        AppTab.EDIT_BOX -> {
                            val activeBox = uiState.homeCurrentTab
                            EditBoxScreen(
                                box = activeBox,
                                userBoxes = uiState.userBoxes,
                                boxNames = uiState.boxNames,
                                hasEmoji = BoxManager.hasBoxEmoji(activeBox, uiState.boxIcons),
                                bottomPadding = animatedNavBarTopOffset,
                                onAction = { action ->
                                    when (action) {
                                        EditBoxAction.ADD_PHOTOS -> {
                                            currentAppTab = AppTab.HOME
                                            onAddPhotosForBox(activeBox)
                                        }
                                        EditBoxAction.REMOVE_PHOTOS -> {
                                            currentAppTab = AppTab.HOME
                                            viewModel.startBoxRemoval(activeBox)
                                        }
                                        EditBoxAction.EDIT_NAME -> {
                                            namingBox = activeBox
                                        }
                                        EditBoxAction.EDIT_EMOJI -> {
                                            currentAppTab = AppTab.HOME
                                            viewModel.startEditingBoxEmoji(activeBox)
                                        }
                                        EditBoxAction.DELETE_BOX -> {
                                            deletingBox = activeBox
                                        }
                                    }
                                }
                            )
                        }
                        AppTab.SEARCH -> {
                            SearchScreen(
                                viewModel = viewModel,
                                settingsViewModel = settingsViewModel,
                                category = uiState.homeCurrentTab,
                                bottomPadding = animatedNavBarTopOffset,
                                expandSearchBarTrigger = expandSearchBarTrigger,
                                onExpandedChange = { isSearchTabExpanded = it },
                                onNavigateToPhotoHome = { photo, tab ->
                                    viewModel.homeCurrentTab = tab
                                    pendingScrollToPhotoId = photo.id
                                    currentAppTab = AppTab.HOME
                                }
                            )
                        }
                        AppTab.MEMORIES -> {
                            MemoriesScreen(
                                viewModel = memoryViewModel,
                                bottomPadding = animatedNavBarTopOffset
                            )
                        }
                        AppTab.MORE -> {
                            MoreScreen(
                                userBoxes = uiState.userBoxes,
                                bottomPadding = animatedNavBarTopOffset,
                                onCreateBox = {
                                    viewModel.createNewBox()
                                    currentAppTab = AppTab.HOME
                                }
                            )
                        }
                    }
                }

                // M3 Expressive Navigation Bar (Home, Edit box, Snippets, Memories, More)
                AnimatedVisibility(
                    visible = showNavigationBar,
                    enter = Motion.slideUpEnter(),
                    exit = Motion.slideDownExit(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(25f)
                        .onSizeChanged { size ->
                            if (size.height > 0) {
                                navBarHeightPx = size.height
                            }
                        }
                ) {
                    SnippetsNavigationBar(
                        currentTab = currentAppTab,
                        onTabSelected = { selectedTab ->
                            if (selectedTab == currentAppTab) {
                                when (selectedTab) {
                                    AppTab.HOME -> {
                                        if (uiState.activePhotoId != null) {
                                            viewModel.closeDetail()
                                        } else {
                                            viewModel.requestScrollToTop()
                                        }
                                    }
                                    AppTab.EDIT_BOX -> {
                                        currentAppTab = AppTab.HOME
                                        onAddPhotosForBox(uiState.homeCurrentTab)
                                    }
                                    AppTab.MEMORIES -> {
                                        val historyMemories = memoryViewModel.historyMemories
                                        val unviewedMemories = historyMemories.filter { !it.isViewed }
                                        if (unviewedMemories.isNotEmpty()) {
                                            val randomMemory = unviewedMemories.random()
                                            val memoryIndex = historyMemories
                                                .indexOfFirst { it.id == randomMemory.id }
                                                .coerceAtLeast(0)
                                            val intent = Intent(context, MemoryActivity::class.java).apply {
                                                putExtra("memory_index", memoryIndex)
                                                putExtra("photo_id", randomMemory.id)
                                            }
                                            context.startActivity(intent)
                                        }
                                    }
                                    AppTab.SEARCH -> {
                                        expandSearchBarTrigger++
                                    }
                                    AppTab.MORE -> Unit
                                }
                            } else {
                                currentAppTab = selectedTab
                            }
                        },
                        windowSizeClass = windowSizeClass,
                        hasActiveSnippetFilter = uiState.selectedFilterSnippets.isNotEmpty(),
                        isSearchActive = uiState.searchQuery.isNotBlank()
                    )
                }

                // M3 Expressive Floating Toolbar (Selection mode)
                AnimatedVisibility(
                    visible = (currentAppTab == AppTab.HOME || currentAppTab == AppTab.SEARCH) && uiState.isSelectionMode,
                    enter = Motion.slideUpEnter(),
                    exit = Motion.slideDownExit(),
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(26f)
                ) {
                    SelectionFloatingToolbar(
                        viewModel = viewModel,
                        onDeleteClick = { viewModel.showBulkDeleteModal = true },
                        bottomPadding = selectionToolbarBottomPadding,
                        scrollBehavior = selectionToolbarScrollBehavior,
                        uiState = uiState
                    )
                }

                val snackbarBottomPadding = when {
                    uiState.isSelectionMode -> selectionToolbarBottomPadding + 88.dp
                    else -> animatedNavBarTopOffset + 16.dp
                }
                SnippetsSnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(30f)
                        .padding(bottom = snackbarBottomPadding)
                )

                HomeModalsHost(
                    viewModel = viewModel,
                    deletingBox = deletingBox,
                    onDismissDeleteBox = { deletingBox = null },
                    onConfirmDeleteBox = { box ->
                        viewModel.deleteBox(box)
                        deletingBox = null
                        currentAppTab = AppTab.HOME
                    },
                    namingBox = namingBox,
                    onDismissNameBox = { namingBox = null },
                    onConfirmNameBox = { box, name ->
                        viewModel.renameBox(box, name)
                        namingBox = null
                    },
                    modifier = Modifier.zIndex(999f)
                )

                if (uiState.showBulkDeleteModal) {
                    DeleteConfirmationDialog(
                        count = uiState.selectedPhotoIds.size,
                        onDismiss = { viewModel.showBulkDeleteModal = false },
                        onConfirm = {
                            viewModel.showBulkDeleteModal = false
                            viewModel.deleteSelectedPhotos(unpublish = false)
                        }
                    )
                }

                if (uiState.showRequestTileDialog) {
                    RequestTileServiceDialog(
                        onDismiss = { viewModel.dismissRequestTileDialog() },
                        onConfirm = { viewModel.confirmRequestTileDialog(context) }
                    )
                }
            }

            AnimatedVisibility(
                visible = showLoadingOverlay,
                enter = Motion.fadeEnter(),
                exit = Motion.fadeExit(),
                modifier = Modifier.fillMaxSize()
            ) {
                BusyOverlay()
            }
        }
    }
