package com.android.snippets.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.android.snippets.data.repository.GroupStore
import com.android.snippets.ui.components.ActionTooltipBox
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.M3IconButton
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.Motion
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringHorizontalOverscrollEffect
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch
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

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != 0) {
            selectedGroupIds = emptySet()
        }
    }

    val isSelectionMode = pagerState.currentPage == 0 && selectedGroupIds.isNotEmpty()
    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val otherPublicGroups by remember(context, myGroups) {
        GroupStore.observeOtherPublicGroups(context)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val lifecycleOwner = LocalLifecycleOwner.current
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
                        navigationIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                        navigationContentDescription = "Back",
                        onNavigationClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            backDispatcher?.onBackPressed()
                                ?: (context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
                                ?: (context as? ComponentActivity)?.finish()
                        },
                        actions = {
                            val leadingShapes = IconButtonShapes(
                                shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                                pressedShape = RoundedCornerShape(10.dp)
                            )
                            val trailingShapes = IconButtonShapes(
                                shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp),
                                pressedShape = RoundedCornerShape(10.dp)
                            )
                            androidx.compose.foundation.layout.Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                M3IconButton(
                                    onClick = {
                                        val options = GmsBarcodeScannerOptions.Builder()
                                            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                                            .enableAutoZoom()
                                            .build()
                                        GmsBarcodeScanning.getClient(context, options)
                                            .startScan()
                                            .addOnSuccessListener { barcode ->
                                                val rawValue = barcode.rawValue?.trim().orEmpty()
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
                                            .addOnFailureListener {
                                                Toast.makeText(context, "Unable to open QR scanner", Toast.LENGTH_SHORT).show()
                                            }
                                    },
                                    icon = Icons.Rounded.QrCodeScanner,
                                    contentDescription = "Scan group QR code",
                                    containerSize = uniformSmallSize,
                                    shapes = leadingShapes,
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                                M3IconButton(
                                    onClick = {
                                        myGroups = GroupStore.addGroup(context)
                                    },
                                    icon = Icons.Rounded.GroupAdd,
                                    contentDescription = "Add group",
                                    containerSize = uniformSmallSize,
                                    shapes = trailingShapes,
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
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
                                text = {
                                    Text(
                                        text = tabTitle,
                                        fontFamily = LocalAppFontFamily.current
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
                    (otherPublicGroups + myGroups.filter { it.isPublic })
                        .distinctBy { it.id }
                        .filter { it.isPublic }
                        .filter { trimmedQuery.isEmpty() || it.name.contains(trimmedQuery, ignoreCase = true) }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (page == 1) {
                                Modifier.padding(top = innerPadding.calculateTopPadding() + 12.dp)
                            } else {
                                Modifier
                            }
                        )
                ) {
                    if (page == 1) {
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
                                            text = "Search groups",
                                            fontFamily = LocalAppFontFamily.current
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = "Search"
                                        )
                                    },
                                    trailingIcon = if (browseSearchQuery.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { browseSearchQuery = "" }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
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
                                .adaptiveContentWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 8.dp)
                        ) {}
                    }

                    if (activeGroups.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (page == 0) Modifier.padding(innerPadding)
                                    else Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            PremiumEmptyState(
                                icon = if (page == 0) Icons.Rounded.Group else Icons.Rounded.Public
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(pageScrollState, overscrollEffect = pageOverscrollEffect)
                                .adaptiveContentWidth()
                                .padding(
                                    top = if (page == 0) innerPadding.calculateTopPadding() + 16.dp else 8.dp,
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
                                    icon = if (isSelectionMode) null else Icons.Rounded.Group,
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
                                val isAlreadyJoined = myGroups.any { it.id == group.id }
                                ExpressiveSegmentedListItem(
                                    index = index,
                                    count = activeGroups.size,
                                    label = group.name,
                                    subtext = "Public",
                                    icon = Icons.Rounded.Group,
                                    leadingContent = groupLeading,
                                    trailingContent = if (!isAlreadyJoined) {
                                        {
                                            M3IconButton(
                                                onClick = {
                                                    myGroups = GroupStore.joinPublicGroup(context, group)
                                                    Toast.makeText(context, "Joined ${group.name}", Toast.LENGTH_SHORT).show()
                                                },
                                                icon = Icons.Rounded.PersonAdd,
                                                contentDescription = "Join ${group.name}",
                                                containerSize = uniformSmallSize
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = if (isAlreadyJoined) {
                                        {
                                            val intent = Intent(context, GroupActivity::class.java).apply {
                                                putExtra(GroupActivity.EXTRA_GROUP_ID, group.id)
                                            }
                                            context.startActivity(intent)
                                        }
                                    } else {
                                        null
                                    }
                                )
                            }
                        }
                    }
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
                                imageVector = Icons.Rounded.Close,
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
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete"
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        val count = selectedGroupIds.size
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = {
                Text(
                    text = if (count == 1) "Delete group?" else "Delete $count groups?",
                    fontFamily = LocalAppFontFamily.current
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
                        fontFamily = LocalAppFontFamily.current
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(
                        text = "Cancel",
                        fontFamily = LocalAppFontFamily.current
                    )
                }
            }
        )
    }
}
