package com.android.snippets.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.ln.android.snippets.R
import com.android.snippets.data.repository.GroupStore
import com.android.snippets.ui.components.ActionTooltipBox
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.Motion
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringHorizontalOverscrollEffect
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BrowseGroupsScreen() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val coroutineScope = rememberCoroutineScope()

    val tabs = remember { listOf("You", "Browse") }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    val pagerOverscrollEffect = rememberSpringHorizontalOverscrollEffect(pagerState)

    var myGroups by remember(context) { mutableStateOf(GroupStore.loadGroups(context)) }
    var selectedGroupIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var browseSearchQuery by remember { mutableStateOf("") }
    var selectedRegion by remember { mutableStateOf<String?>(null) }
    var showRegionPicker by remember { mutableStateOf(false) }
    var isRefreshingBrowse by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    val pullToRefreshState = rememberPullToRefreshState()

    val qrScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val rawValue = result.data?.getStringExtra(QrScannerActivity.EXTRA_QR_RESULT)?.trim().orEmpty()
            val parsedUri = runCatching { Uri.parse(rawValue) }.getOrNull()
            if (parsedUri?.scheme == "snippets" && parsedUri.host == "group") {
                val scannedGroupId = parsedUri.lastPathSegment?.takeIf { it.isNotBlank() }
                val scannedGroupName = parsedUri.getQueryParameter("name")
                if (scannedGroupId != null) {
                    val joined = GroupStore.joinOrGetGroup(context, scannedGroupId, scannedGroupName)
                    myGroups = GroupStore.loadGroups(context)
                    val intent = Intent(context, GroupActivity::class.java).apply {
                        putExtra(GroupActivity.EXTRA_GROUP_ID, joined.id)
                    }
                    context.startActivity(intent)
                } else {
                    Toast.makeText(context, "Invalid group QR code", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, "Invalid group QR code", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != 0) {
            selectedGroupIds = emptySet()
        }
    }

    val isSelectionMode = pagerState.currentPage == 0 && selectedGroupIds.isNotEmpty()
    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val otherPublicGroups by remember(context, myGroups, refreshTrigger) {
        GroupStore.observeOtherPublicGroups(context)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val allPublicGroups = remember(otherPublicGroups, myGroups) {
        (otherPublicGroups + myGroups.filter { it.isPublic })
            .distinctBy { it.id }
            .filter { it.isPublic }
    }

    val availableRegions = remember(allPublicGroups) {
        val localeRegions = Locale.getISOCountries().mapNotNull { code ->
            Locale("", code).displayCountry.trim().takeIf { it.isNotBlank() }
        }
        val groupRegions = allPublicGroups.mapNotNull { it.regionId.trim().takeIf { r -> r.isNotBlank() } }
        (groupRegions + localeRegions).distinct().sorted()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    ClearFocusOnImeHide()
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                myGroups = GroupStore.loadGroups(context)
                selectedGroupIds = selectedGroupIds.filter { id -> myGroups.any { it.id == id } }.toSet()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    PredictiveBackHandler(enabled = isSelectionMode) { progress ->
        try {
            progress.collect { }
            selectedGroupIds = emptySet()
        } catch (_: CancellationException) {}
    }

    val uniformSmallSize = IconButtonDefaults.smallContainerSize(
        IconButtonDefaults.IconButtonWidthOption.Uniform
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                Column {
                    SmallFlexibleAppBar(
                        title = "Groups",
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        navigationIcon = R.drawable.ic_arrow_back,
                        navigationContentDescription = "Back",
                        onNavigationClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            backDispatcher?.onBackPressed()
                                ?: (context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
                                ?: (context as? ComponentActivity)?.finish()
                        },
                        actions = {
                            if (pagerState.currentPage == 1) {
                                FilledIconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        showRegionPicker = true
                                    },
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.size(uniformSmallSize)
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_globe_rounded),
                                            contentDescription = selectedRegion ?: "Filter by region",
                                            modifier = Modifier.size(IconButtonDefaults.smallIconSize)
                                        )
                                    }
                                }
                            } else {
                                ButtonGroup(
                                    overflowIndicator = { menuState ->
                                        ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
                                    },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    customItem(
                                        buttonGroupContent = {
                                            val interactionSource = remember { MutableInteractionSource() }
                                            FilledIconButton(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                    qrScannerLauncher.launch(Intent(context, QrScannerActivity::class.java))
                                                },
                                                shapes = IconButtonDefaults.shapes(),
                                                interactionSource = interactionSource,
                                                modifier = Modifier.animateWidth(interactionSource)
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_qr_code_scanner),
                                                    contentDescription = "Scan group QR code"
                                                )
                                            }
                                        },
                                        menuContent = { state ->
                                            DropdownMenuItem(
                                                text = { Text("Scan QR code", fontFamily = LocalAppFontFamily.current) },
                                                leadingIcon = { Icon(painter = painterResource(id = R.drawable.ic_qr_code_scanner), contentDescription = null) },
                                                onClick = {
                                                    state.dismiss()
                                                    qrScannerLauncher.launch(Intent(context, QrScannerActivity::class.java))
                                                }
                                            )
                                        }
                                    )
                                    customItem(
                                        buttonGroupContent = {
                                            val interactionSource = remember { MutableInteractionSource() }
                                            FilledIconButton(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                    myGroups = GroupStore.addGroup(context)
                                                },
                                                shapes = IconButtonDefaults.shapes(),
                                                interactionSource = interactionSource,
                                                modifier = Modifier.animateWidth(interactionSource)
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_group_add),
                                                    contentDescription = "Add group"
                                                )
                                            }
                                        },
                                        menuContent = { state ->
                                            DropdownMenuItem(
                                                text = { Text("Add group", fontFamily = LocalAppFontFamily.current) },
                                                leadingIcon = { Icon(painter = painterResource(id = R.drawable.ic_group_add), contentDescription = null) },
                                                onClick = {
                                                    state.dismiss()
                                                    myGroups = GroupStore.addGroup(context)
                                                }
                                            )
                                        }
                                    )
                                    customItem(
                                        buttonGroupContent = {
                                            val interactionSource = remember { MutableInteractionSource() }
                                            FilledIconButton(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                    context.startActivity(Intent(context, GroupHistoryActivity::class.java))
                                                },
                                                shapes = IconButtonDefaults.shapes(),
                                                interactionSource = interactionSource,
                                                modifier = Modifier.animateWidth(interactionSource)
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_history),
                                                    contentDescription = "Group history"
                                                )
                                            }
                                        },
                                        menuContent = { state ->
                                            DropdownMenuItem(
                                                text = { Text("Group history", fontFamily = LocalAppFontFamily.current) },
                                                leadingIcon = { Icon(painter = painterResource(id = R.drawable.ic_history), contentDescription = null) },
                                                onClick = {
                                                    state.dismiss()
                                                    context.startActivity(Intent(context, GroupHistoryActivity::class.java))
                                                }
                                            )
                                        }
                                    )
                                }
                            }
                        },
                        scrollBehavior = scrollBehavior
                    )

                    SecondaryTabRow(
                        selectedTabIndex = pagerState.currentPage,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        tabs.forEachIndexed { index, tabTitle ->
                            val isSelected = pagerState.currentPage == index
                            Tab(
                                selected = isSelected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(index)
                                    }
                                },
                                modifier = Modifier.clip(
                                    RoundedCornerShape(
                                        topStart = 16.dp,
                                        topEnd = 16.dp,
                                        bottomStart = 4.dp,
                                        bottomEnd = 4.dp
                                    )
                                ),
                                text = {
                                    Text(
                                        text = tabTitle,
                                        fontFamily = LocalAppFontFamily.current,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            )
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) { innerPadding ->
            HorizontalPager(
                state = pagerState,
                overscrollEffect = pagerOverscrollEffect,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val pageScrollState = rememberScrollState()
                val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect(pageScrollState)
                val activeGroups = if (page == 0) {
                    myGroups
                } else {
                    val trimmedQuery = browseSearchQuery.trim()
                    val activeRegion = selectedRegion
                    allPublicGroups
                        .filter { activeRegion == null || it.regionId.equals(activeRegion, ignoreCase = true) }
                        .filter { trimmedQuery.isEmpty() || it.name.contains(trimmedQuery, ignoreCase = true) }
                        .take(10)
                }

                val browseSearchBar: @Composable () -> Unit = {
                    SearchBar(
                        inputField = {
                            SearchBarDefaults.InputField(
                                query = browseSearchQuery,
                                onQueryChange = { browseSearchQuery = it },
                                onSearch = {},
                                expanded = false,
                                onExpandedChange = {},
                                placeholder = {
                                    Text(
                                        text = selectedRegion?.let { "Search groups in $it" } ?: "Search groups",
                                        fontFamily = LocalAppFontFamily.current
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_search),
                                        contentDescription = "Search"
                                    )
                                },
                                trailingIcon = if (browseSearchQuery.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { browseSearchQuery = "" }) {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_close),
                                                contentDescription = "Clear search"
                                            )
                                        }
                                    }
                                } else {
                                    null
                                }
                            )
                        },
                        expanded = false,
                        onExpandedChange = {},
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        colors = SearchBarDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceBright
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .padding(top = 12.dp)
                    ) {}
                }

                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    val listContent: @Composable () -> Unit = {
                        if (activeGroups.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(pageScrollState, overscrollEffect = pageOverscrollEffect)
                                    .padding(innerPadding)
                                    .padding(horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                PremiumEmptyState(
                                    icon = if (page == 0) R.drawable.ic_group else R.drawable.ic_public,
                                    fillContainer = false
                                )
                                if (page == 1) {
                                    browseSearchBar()
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(pageScrollState, overscrollEffect = pageOverscrollEffect)
                                    .adaptiveContentWidth()
                                    .padding(
                                        top = innerPadding.calculateTopPadding() + 16.dp,
                                        bottom = innerPadding.calculateBottomPadding() + if (isSelectionMode) 96.dp else 24.dp,
                                        start = 16.dp,
                                        end = 16.dp
                                    ),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                activeGroups.forEachIndexed { index, group ->
                                    val isSelected = group.id in selectedGroupIds
                                    val toggleSelection = {
                                        selectedGroupIds = if (isSelected) {
                                            selectedGroupIds - group.id
                                        } else {
                                            selectedGroupIds + group.id
                                        }
                                    }

                                    val groupLeading: (@Composable () -> Unit)? = if (page == 0 && isSelectionMode) {
                                        {
                                            Checkbox(
                                                checked = isSelected,
                                                onCheckedChange = {
                                                    haptic.performHapticFeedback(
                                                        if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                                                    )
                                                    toggleSelection()
                                                },
                                                modifier = Modifier.padding(end = 10.dp)
                                            )
                                        }
                                    } else if (group.photoUri.isNotBlank()) {
                                        {
                                            AsyncImage(
                                                model = group.photoUri,
                                                contentDescription = group.name,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(CircleShape),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                    } else {
                                        null
                                    }

                                    if (page == 0) {
                                        ExpressiveSegmentedListItem(
                                            index = index,
                                            count = activeGroups.size,
                                            label = group.name,
                                            subtext = if (group.isPublic) "Public" else "Private",
                                            icon = if (isSelectionMode) null else R.drawable.ic_group,
                                            leadingContent = groupLeading,
                                            selected = isSelected,
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                toggleSelection()
                                            },
                                            onClick = {
                                                if (isSelectionMode) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                    toggleSelection()
                                                } else {
                                                    val intent = Intent(context, GroupActivity::class.java).apply {
                                                        putExtra(GroupActivity.EXTRA_GROUP_ID, group.id)
                                                    }
                                                    context.startActivity(intent)
                                                }
                                            }
                                        )
                                    } else {
                                        ExpressiveSegmentedListItem(
                                            index = index,
                                            count = activeGroups.size,
                                            label = group.name,
                                            subtext = group.regionId.ifBlank { "Public" },
                                            icon = R.drawable.ic_group,
                                            leadingContent = groupLeading,
                                            onClick = {
                                                val intent = Intent(context, GroupActivity::class.java).apply {
                                                    putExtra(GroupActivity.EXTRA_GROUP_ID, group.id)
                                                    putExtra(GroupActivity.EXTRA_GROUP_NAME, group.name)
                                                    putExtra(GroupActivity.EXTRA_GROUP_REGION, group.regionId)
                                                    putExtra(GroupActivity.EXTRA_GROUP_IS_PUBLIC, group.isPublic)
                                                }
                                                context.startActivity(intent)
                                            }
                                        )
                                    }
                                }
                                if (page == 1) {
                                    browseSearchBar()
                                }
                            }
                        }
                    }

                    if (page == 1) {
                        PullToRefreshBox(
                            isRefreshing = isRefreshingBrowse,
                            onRefresh = {
                                if (!isRefreshingBrowse) {
                                    coroutineScope.launch {
                                        isRefreshingBrowse = true
                                        refreshTrigger++
                                        delay(650L)
                                        isRefreshingBrowse = false
                                    }
                                }
                            },
                            state = pullToRefreshState,
                            indicator = {
                                PullToRefreshDefaults.LoadingIndicator(
                                    state = pullToRefreshState,
                                    isRefreshing = isRefreshingBrowse,
                                    modifier = Modifier.align(Alignment.TopCenter)
                                )
                            },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            listContent()
                        }
                    } else {
                        listContent()
                    }
                }
            }
        }

        // Bottom floating toolbar (Close + filled Delete) shown only in selection mode
        AnimatedVisibility(
            visible = isSelectionMode,
            enter = Motion.slideUpEnter(),
            exit = Motion.slideDownExit(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
                        toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = -(navBarBottomInset + 16.dp))
                ) {
                    ActionTooltipBox(tooltip = "Close") { _ ->
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                selectedGroupIds = emptySet()
                            }
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_close),
                                contentDescription = "Close"
                            )
                        }
                    }

                    ActionTooltipBox(tooltip = "Delete") { _ ->
                        FilledIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                showDeleteConfirm = true
                            },
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_delete),
                                contentDescription = "Delete"
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRegionPicker) {
        RegionsPickerBottomSheet(
            regions = availableRegions,
            selectedRegion = selectedRegion,
            onSelectRegion = { region ->
                selectedRegion = region
                showRegionPicker = false
            },
            onDismiss = { showRegionPicker = false }
        )
    }

    if (showDeleteConfirm) {
        val count = selectedGroupIds.size
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = {
                Text(
                    text = if (count == 1) "Delete group?" else "Delete $count groups?",
                    fontFamily = LocalAppFontFamily.current,
                    fontWeight = FontWeight.Medium
                )
            },
            text = {
                Text(
                    text = if (count == 1) {
                        "This will remove the selected group from your groups."
                    } else {
                        "This will remove $count selected groups from your groups."
                    },
                    fontFamily = LocalAppFontFamily.current
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        myGroups = GroupStore.deleteGroups(context, selectedGroupIds)
                        selectedGroupIds = emptySet()
                        showDeleteConfirm = false
                    }
                ) {
                    Text(
                        text = "Delete",
                        fontFamily = LocalAppFontFamily.current,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(
                        text = "Cancel",
                        fontFamily = LocalAppFontFamily.current,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegionsPickerBottomSheet(
    regions: List<String>,
    selectedRegion: String?,
    onSelectRegion: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    ClearFocusOnImeHide()

    val filteredRegions = remember(regions, query) {
        val trimmed = query.trim()
        val base = if (trimmed.isEmpty()) regions else regions.filter { it.contains(trimmed, ignoreCase = true) }
        listOf<String?>(null) + base
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SearchBar(
                inputField = {
                    SearchBarDefaults.InputField(
                        query = query,
                        onQueryChange = { query = it },
                        onSearch = {},
                        expanded = false,
                        onExpandedChange = {},
                        placeholder = {
                            Text(
                                text = "Search regions",
                                fontFamily = LocalAppFontFamily.current
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_search),
                                contentDescription = "Search"
                            )
                        },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_close),
                                        contentDescription = "Clear search"
                                    )
                                }
                            }
                        } else {
                            null
                        }
                    )
                },
                expanded = false,
                onExpandedChange = {},
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = SearchBarDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceBright
                ),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp)
            ) {}

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                    .selectableGroup()
                    .adaptiveContentWidth()
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = navBarBottomInset + 24.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                filteredRegions.forEachIndexed { index, region ->
                    val isSelected = selectedRegion == region
                    val label = region ?: "All regions"
                    ExpressiveSegmentedListItem(
                        index = index,
                        count = filteredRegions.size,
                        label = label,
                        selected = isSelected,
                        modifier = Modifier.semantics { role = Role.RadioButton },
                        leadingContent = {
                            RadioButton(
                                selected = isSelected,
                                onClick = null,
                                modifier = Modifier.padding(end = 10.dp)
                            )
                        },
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelectRegion(region)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ClearFocusOnImeHide() {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    var wasImeVisible by remember { mutableStateOf(false) }

    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible) {
            focusManager.clearFocus(force = true)
        }
        wasImeVisible = isImeVisible
    }
}
