package com.android.snippets.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarScrollBehavior
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.snippets.model.Photo
import com.android.snippets.ui.components.BoxTabBar
import com.android.snippets.ui.components.HomeModalsHost
import com.android.snippets.ui.components.HomePager
import com.android.snippets.ui.util.smoothScrollToItemSlow
import com.android.snippets.viewmodel.SettingsViewModel
import com.android.snippets.viewmodel.SnippetsViewModel
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun HomeScreen(
    viewModel: SnippetsViewModel,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    listStates: MutableMap<String, LazyStaggeredGridState> = remember { mutableStateMapOf() },
    tabRowScrollState: ScrollState = rememberScrollState(),
    isSearchOpen: Boolean = false,
    onSearchOpenChange: (Boolean) -> Unit = {},
    bottomGridPadding: Dp = 180.dp,
    fabBottomPadding: Dp = 0.dp,
    isActiveTab: Boolean = true,
    pendingScrollToPhotoId: String? = null,
    onScrollToPhotoHandled: () -> Unit = {},
    selectionToolbarScrollBehavior: FloatingToolbarScrollBehavior? = null,
    onAddPhotosClick: (String) -> Unit = {},
    onChromeStateChange: (isPhotoCardExpanded: Boolean, isHiddenByScroll: Boolean, isAnyPopupActive: Boolean) -> Unit = { _, _, _ -> }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val emojiFocusRequester = remember { FocusRequester() }
    val emojiTextFieldState = rememberTextFieldState()
    var lastHandledEmojiKeyboardRequestCount by remember {
        mutableLongStateOf(0L)
    }

    var modalPhoto by remember { mutableStateOf<Photo?>(null) }
    var showAddModal by remember { mutableStateOf(false) }
    var showDeleteModal by remember { mutableStateOf(false) }
    var showEditPhotoDialog by remember { mutableStateOf(false) }
    var photoIdPendingChange by rememberSaveable { mutableStateOf<String?>(null) }

    val changePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val targetPhotoId = photoIdPendingChange
        photoIdPendingChange = null
        if (uri != null && targetPhotoId != null) {
            viewModel.replacePhotoImage(targetPhotoId, uri)
        }
    }

    val isAnyPopupActive = showAddModal || showDeleteModal ||
            showEditPhotoDialog ||
            uiState.showBulkAddToBoxDialog || uiState.showBulkDeleteModal ||
            uiState.showCreateDialog

    PredictiveBackHandler(enabled = isActiveTab && uiState.isSelectionMode) { progress ->
        try {
            progress.collect { }
            if (isSearchOpen) {
                onSearchOpenChange(false)
                viewModel.searchQuery = ""
                focusManager.clearFocus()
            } else if (uiState.searchQuery.isNotEmpty()) {
                viewModel.searchQuery = ""
            } else {
                viewModel.clearSelection()
            }
        } catch (_: CancellationException) {}
    }

    PredictiveBackHandler(enabled = isActiveTab && (isSearchOpen || uiState.searchQuery.isNotEmpty()) && !uiState.isSelectionMode) { progress ->
        try {
            progress.collect { }
            onSearchOpenChange(false)
            viewModel.searchQuery = ""
            focusManager.clearFocus()
        } catch (_: CancellationException) {}
    }

    PredictiveBackHandler(
        enabled = isActiveTab &&
            uiState.activePhotoId != null &&
            (uiState.activePhotoTab == null || uiState.activePhotoTab == uiState.homeCurrentTab)
    ) { progress ->
        try {
            progress.collect { }
            viewModel.closeDetail()
        } catch (_: CancellationException) {}
    }

    PredictiveBackHandler(enabled = isActiveTab && uiState.editingBoxEmoji != null) { progress ->
        try {
            progress.collect { }
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            viewModel.cancelEditingBoxEmoji()
        } catch (_: CancellationException) {}
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                keyboardController?.hide()
                focusManager.clearFocus(force = true)
                if (viewModel.editingBoxEmoji != null) {
                    viewModel.cancelEditingBoxEmoji()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val pageTabs = remember(uiState.userBoxes, uiState.boxOrder) {
        listOf("Box") + uiState.orderedBoxes
    }

    val normalizedHomeTab = when (uiState.homeCurrentTab) {
        "Home" -> "Box"
        else -> uiState.homeCurrentTab
    }
    val initialPage = remember(pageTabs) { pageTabs.indexOf(normalizedHomeTab).coerceAtLeast(0) }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pageTabs.size })

    var savedCollectionsScrollPosition by rememberSaveable { mutableIntStateOf(0) }
    var previousPendingAssignment by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.pendingBoxAssignment) {
        val currentAssignment = uiState.pendingBoxAssignment
        if (currentAssignment != null && previousPendingAssignment == null) {
            savedCollectionsScrollPosition = tabRowScrollState.value
        } else if (currentAssignment == null && previousPendingAssignment != null) {
            if (uiState.homeCurrentTab == previousPendingAssignment) {
                tabRowScrollState.scrollTo(savedCollectionsScrollPosition)
            }
        }
        previousPendingAssignment = currentAssignment
    }

    LaunchedEffect(viewModel.scrollToTopTrigger) {
        if (viewModel.scrollToTopTrigger != 0L) {
            listStates.values.forEach { state ->
                try {
                    state.scrollToItem(0)
                } catch (_: Exception) {}
            }
        }
    }

    val currentTab = pageTabs.getOrNull(pagerState.currentPage) ?: "Box"

    var isFirstTabLoad by remember { mutableStateOf(true) }

    LaunchedEffect(currentTab) {
        val editingBox = viewModel.editingBoxEmoji
        val normalizedEditingBox = when (editingBox) {
            "Home" -> "Box"
            else -> editingBox
        }
        val normalizedCurrentTab = when (currentTab) {
            "Home" -> "Box"
            else -> currentTab
        }
        if (editingBox != null && normalizedEditingBox != normalizedCurrentTab) {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            viewModel.cancelEditingBoxEmoji()
        }
        if (isFirstTabLoad) {
            isFirstTabLoad = false
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    val currentTabs by rememberUpdatedState(pageTabs)
    LaunchedEffect(pagerState) {
        snapshotFlow { Pair(pagerState.isScrollInProgress, pagerState.settledPage) }
            .collect { (isScrolling, settled) ->
                if (!isScrolling) {
                    val settledTab = currentTabs.getOrNull(settled) ?: "Box"
                    if (viewModel.homeCurrentTab != settledTab) {
                        viewModel.homeCurrentTab = settledTab
                    }
                }
            }
    }

    LaunchedEffect(viewModel.homeCurrentTab, pageTabs) {
        val targetTab = when (viewModel.homeCurrentTab) {
            "Home" -> "Box"
            else -> viewModel.homeCurrentTab
        }
        val targetIndex = pageTabs.indexOf(targetTab)
        if (targetIndex != -1 && targetIndex != pagerState.currentPage) {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    LaunchedEffect(uiState.emojiKeyboardRequestCount) {
        val requestCount = uiState.emojiKeyboardRequestCount
        if (requestCount > lastHandledEmojiKeyboardRequestCount) {
            lastHandledEmojiKeyboardRequestCount = requestCount
            val editingCol = viewModel.editingBoxEmoji
            if (editingCol != null) {
                emojiTextFieldState.clearText()
                focusManager.clearFocus(force = true)
                withFrameNanos { }
                if (viewModel.editingBoxEmoji == editingCol) {
                    emojiFocusRequester.requestFocus()
                    withFrameNanos { }
                    keyboardController?.show()
                }
            }
        }
    }

    LaunchedEffect(emojiTextFieldState) {
        snapshotFlow { emojiTextFieldState.text.toString() }
            .collectLatest { text ->
                val emoji = text.trim()
                val editingCol = viewModel.editingBoxEmoji
                if (editingCol != null && emoji.isNotEmpty()) {
                    viewModel.updateEditingEmojiPreview(editingCol, emoji)
                    delay(600)
                    keyboardController?.hide()
                    focusManager.clearFocus(force = true)
                    viewModel.finalizeBoxEmoji(editingCol, emoji)
                }
            }
    }

    val flatPhotosRaw = remember(
        uiState.photos,
        uiState.selectedFilterSnippets,
        uiState.photoSortType,
        uiState.boxNames,
        uiState.userBoxes
    ) {
        uiState.homePhotos
    }

    LaunchedEffect(uiState.activePhotoId, uiState.activePhotoTab, currentTab) {
        val activeId = uiState.activePhotoId
        if (activeId != null && (uiState.activePhotoTab == null || uiState.activePhotoTab == currentTab)) {
            val tabPhotos = uiState.getFilteredPhotosForTab(currentTab, includeSearchQuery = false)
            val targetIndex = tabPhotos.indexOfFirst { it.id == activeId }
            if (targetIndex != -1) {
                val gridState = listStates.getOrPut(currentTab) { LazyStaggeredGridState() }
                delay(180)
                gridState.smoothScrollToItemSlow(targetIndex, targetOffsetPx = 24)
            }
        }
    }

    LaunchedEffect(pendingScrollToPhotoId, currentTab) {
        if (pendingScrollToPhotoId != null) {
            val tabPhotos = uiState.getFilteredPhotosForTab(currentTab, includeSearchQuery = false)
            val targetIndex = tabPhotos.indexOfFirst { it.id == pendingScrollToPhotoId }
            if (targetIndex != -1) {
                val gridState = listStates.getOrPut(currentTab) { LazyStaggeredGridState() }
                val startIndex = (targetIndex - 4).coerceAtLeast(0)
                gridState.scrollToItem(startIndex)
                withFrameNanos { }
                if (targetIndex != startIndex) {
                    delay(80)
                    gridState.smoothScrollToItemSlow(
                        targetIndex = targetIndex,
                        targetOffsetPx = 24,
                        durationMillis = 1200,
                        onlyIfOutOfView = false
                    )
                }
            }
            onScrollToPhotoHandled()
        }
    }

    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val currentGridState = listStates[currentTab] ?: listStates.getOrPut(currentTab) { LazyStaggeredGridState() }

    val isCurrentTabScrolled by remember(currentTab, currentGridState) {
        derivedStateOf {
            currentGridState.firstVisibleItemIndex > 0 || currentGridState.firstVisibleItemScrollOffset > 4
        }
    }

    val activePhotoId = uiState.activePhotoId
    val activePhotoTab = uiState.activePhotoTab
    val isPhotoCardExpanded = remember(
        activePhotoId,
        activePhotoTab,
        currentTab,
        uiState.photos,
        uiState.selectedFilterSnippets,
        uiState.photoSortType,
        uiState.boxIcons,
        uiState.boxNames,
        uiState.userBoxes
    ) {
        activePhotoId != null &&
            (activePhotoTab == null || activePhotoTab == currentTab) &&
            uiState.getFilteredPhotosForTab(currentTab, includeSearchQuery = false).any { it.id == activePhotoId }
    }
    val isPhotoCardExpandedState by rememberUpdatedState(isPhotoCardExpanded)
    val hideNavigationBarOnScroll = settingsViewModel.hideNavigationBarOnScroll
    var isNavBarHiddenByScroll by remember { mutableStateOf(false) }
    val navBarScrollThresholdPx = with(density) { 16.dp.toPx() }
    var accumulatedNavBarScrollPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(hideNavigationBarOnScroll, currentTab, isCurrentTabScrolled) {
        if (!hideNavigationBarOnScroll || !isCurrentTabScrolled) {
            isNavBarHiddenByScroll = false
            accumulatedNavBarScrollPx = 0f
        }
    }

    LaunchedEffect(currentTab, isPhotoCardExpanded) {
        accumulatedNavBarScrollPx = 0f
        if (!isPhotoCardExpanded && !isCurrentTabScrolled) {
            isNavBarHiddenByScroll = false
        }
    }

    LaunchedEffect(currentTab) {
        isNavBarHiddenByScroll = false
    }

    LaunchedEffect(isPhotoCardExpanded, isNavBarHiddenByScroll, isAnyPopupActive) {
        onChromeStateChange(isPhotoCardExpanded, isNavBarHiddenByScroll, isAnyPopupActive)
    }

    val navBarNestedScrollConnection = remember(hideNavigationBarOnScroll, navBarScrollThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!hideNavigationBarOnScroll || isPhotoCardExpandedState) return Offset.Zero
                val dy = consumed.y
                if (dy == 0f) return Offset.Zero

                if ((dy < 0f && accumulatedNavBarScrollPx > 0f) ||
                    (dy > 0f && accumulatedNavBarScrollPx < 0f)
                ) {
                    accumulatedNavBarScrollPx = 0f
                }
                accumulatedNavBarScrollPx += dy

                if (accumulatedNavBarScrollPx <= -navBarScrollThresholdPx) {
                    isNavBarHiddenByScroll = true
                    accumulatedNavBarScrollPx = 0f
                } else if (accumulatedNavBarScrollPx >= navBarScrollThresholdPx) {
                    isNavBarHiddenByScroll = false
                    accumulatedNavBarScrollPx = 0f
                }
                return Offset.Zero
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { focusManager.clearFocus() })
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(navBarNestedScrollConnection)
                    .then(
                        if (uiState.isSelectionMode && selectionToolbarScrollBehavior != null) {
                            Modifier.nestedScroll(selectionToolbarScrollBehavior)
                        } else Modifier
                    )
            ) {
                var topBarHeightPx by remember { mutableIntStateOf(0) }
                val topGridPadding = if (topBarHeightPx > 0) {
                    with(density) { topBarHeightPx.toDp() } + 8.dp
                } else {
                    statusBarTop + 64.dp + 72.dp + 8.dp
                }

                val selectionPage by remember(pagerState) {
                    derivedStateOf {
                        val targetPage = if (pagerState.isScrollInProgress) pagerState.targetPage else pagerState.currentPage
                        val settledPage = pagerState.settledPage
                        val scrollProgress = if (pagerState.isScrollInProgress) {
                            val pageDistance = abs(targetPage - settledPage)
                            if (pageDistance == 0) {
                                0f
                            } else {
                                abs((pagerState.currentPage + pagerState.currentPageOffsetFraction) - settledPage) /
                                    pageDistance.toFloat()
                            }
                        } else {
                            1f
                        }
                        if (pagerState.isScrollInProgress && scrollProgress < 0.7f) settledPage else targetPage
                    }
                }
                var optimisticTabTarget by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(pagerState) {
                    var wasScrolling = false
                    snapshotFlow { pagerState.isScrollInProgress to pagerState.settledPage }
                        .collect { (isScrolling, settled) ->
                            if (isScrolling) {
                                wasScrolling = true
                            } else if (wasScrolling || pageTabs.getOrNull(settled) == optimisticTabTarget) {
                                wasScrolling = false
                                optimisticTabTarget = null
                            }
                        }
                }

                val activeTabTarget = optimisticTabTarget ?: (pageTabs.getOrNull(selectionPage) ?: "Box")

                // 1. Photo Feed Pager
                HomePager(
                    pagerState = pagerState,
                    pageTabs = pageTabs,
                    flatPhotosRaw = flatPhotosRaw,
                    uiState = uiState,
                    viewModel = viewModel,
                    settingsViewModel = settingsViewModel,
                    listStates = listStates,
                    topGridPadding = topGridPadding,
                    bottomGridPadding = bottomGridPadding,
                    onPhotoClick = { photo ->
                        if (uiState.isSelectionMode) {
                            viewModel.toggleSelection(photo.id, tab = currentTab)
                        } else {
                            val isExpanding = uiState.activePhotoId != photo.id || uiState.activePhotoTab != currentTab
                            if (isExpanding) {
                                viewModel.openDetail(photo.id, tab = currentTab)
                            } else {
                                viewModel.closeDetail()
                            }
                        }
                    },
                    onPhotoLongClick = { photo ->
                        if (!uiState.isSelectionMode) viewModel.toggleSelection(photo.id, tab = currentTab)
                    },
                    onAddSnippet = { photo ->
                        viewModel.requestAddSnippet(
                            photo = photo,
                            onShowNameModal = {
                                modalPhoto = it
                                showEditPhotoDialog = true
                            },
                            onShowAddModal = {
                                modalPhoto = it
                                showAddModal = true
                            }
                        )
                    },
                    onEditPhoto = { photo ->
                        modalPhoto = photo
                        showEditPhotoDialog = true
                    },
                    onChangePhoto = { photo ->
                        photoIdPendingChange = photo.id
                        changePhotoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onDeletePhoto = { photo ->
                        modalPhoto = photo
                        showDeleteModal = true
                    }
                )

                // 2. Full-width App Bar Box (box tab bar)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .zIndex(10f)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .onSizeChanged { size ->
                            if (size.height > 0) {
                                topBarHeightPx = size.height
                            }
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = statusBarTop)
                    ) {
                        // Box Tab Bar
                        BoxTabBar(
                            allTabs = pageTabs,
                            activeTabTarget = activeTabTarget,
                            currentTab = currentTab,
                            pageTabs = pageTabs,
                            pagerState = pagerState,
                            viewModel = viewModel,
                            tabRowScrollState = tabRowScrollState,
                            statusBarTop = 0.dp,
                            boxTabBarOffset = 0.dp,
                            boxTabBarAlpha = 1f,
                            userBoxes = uiState.userBoxes,
                            boxIcons = uiState.boxIcons,
                            boxNames = uiState.boxNames,
                            selectedPhotoCount = if (uiState.selectionTab == null || uiState.selectionTab == currentTab) {
                                uiState.selectedPhotoIds.size
                            } else {
                                0
                            },
                            onTabSelected = { selected -> optimisticTabTarget = selected },
                            onScrollCarouselToTop = {
                                scope.launch {
                                    try {
                                        currentGridState.animateScrollToItem(0)
                                    } catch (_: Exception) {}
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // 3. Photo Modals
                HomeModalsHost(
                    viewModel = viewModel,
                    modalPhoto = modalPhoto,
                    showAddModal = showAddModal,
                    onCloseAddModal = {
                        showAddModal = false
                        modalPhoto = null
                    },
                    showDeleteModal = showDeleteModal,
                    onCloseDeleteModal = {
                        showDeleteModal = false
                        modalPhoto = null
                    },
                    showEditPhotoDialog = showEditPhotoDialog,
                    onCloseEditPhotoDialog = {
                        showEditPhotoDialog = false
                        modalPhoto = null
                    },
                    modifier = Modifier.zIndex(999f)
                )

                // 4. Hidden text field to open keyboard for emoji selection
                BasicTextField(
                    state = emojiTextFieldState,
                    modifier = Modifier
                        .size(1.dp)
                        .focusRequester(emojiFocusRequester),
                    inputTransformation = EmojiInputTransformation,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Done
                    ),
                    onKeyboardAction = {
                        val editingCol = viewModel.editingBoxEmoji
                        val emoji = emojiTextFieldState.text.toString().trim()
                        if (editingCol != null && emoji.isNotEmpty()) {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            viewModel.finalizeBoxEmoji(editingCol, emoji)
                        } else {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            viewModel.cancelEditingBoxEmoji()
                        }
                    }
                )

                if (!uiState.isSelectionMode && uiState.activePhotoId == null) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val capturePhotoLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.StartActivityForResult()
                    ) { result ->
                        if (result.resultCode == Activity.RESULT_OK) {
                            val uriStr = result.data?.getStringExtra(PhotoCaptureActivity.EXTRA_CAPTURED_URI)
                            if (!uriStr.isNullOrBlank()) {
                                val uri = Uri.parse(uriStr)
                                if (currentTab != "Box" && currentTab != "Home") {
                                    viewModel.addPhotosToBox(listOf(uri), currentTab)
                                } else {
                                    viewModel.addPhotos(listOf(uri))
                                }
                            }
                        }
                    }

                    com.android.snippets.ui.components.SnippetsFABMenu(
                        onAddPhotos = { onAddPhotosClick(currentTab) },
                        onCapturePhoto = {
                            capturePhotoLauncher.launch(Intent(context, PhotoCaptureActivity::class.java))
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = fabBottomPadding)
                    )
                }
            }
        }
    }
}

private object EmojiInputTransformation : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val emojiOnly = asCharSequence().filter { char ->
            val type = Character.getType(char)
            type == Character.SURROGATE.toInt() ||
                type == Character.OTHER_SYMBOL.toInt() ||
                char.code > 0x2000
        }
        if (emojiOnly.length > 8) {
            val latest = emojiOnly.takeLast(4).toString()
            replace(0, length, latest)
        } else if (emojiOnly != asCharSequence()) {
            replace(0, length, emojiOnly)
        }
    }
}
