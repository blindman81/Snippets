package com.android.snippets.ui

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.snippets.data.repository.GroupStore
import com.android.snippets.logic.PhotoSearchHelper
import com.android.snippets.model.ThemePreference
import com.android.snippets.ui.components.ActionTooltipBox
import com.android.snippets.ui.components.M3IconButton
import com.android.snippets.ui.components.Scrollbar
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.components.modals.SaveShareFormatDialog
import com.android.snippets.ui.util.Motion
import com.android.snippets.ui.util.PhotoCardExporter
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.SettingsViewModel
import com.android.snippets.viewmodel.SnippetsViewModel
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GroupScreen(
    groupId: String,
    snippetsViewModel: SnippetsViewModel,
    settingsViewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val gridState = rememberLazyStaggeredGridState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(gridState)
    val uiState by snippetsViewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    var activeGroupId by remember(groupId) { mutableStateOf(groupId) }
    var group by remember(activeGroupId) {
        mutableStateOf(GroupStore.getGroupById(context, activeGroupId))
    }
    var showQrOverlay by remember { mutableStateOf(false) }
    var expandedPhotoId by remember { mutableStateOf<String?>(null) }
    var selectedPhotoIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showShareFormatDialog by remember { mutableStateOf(false) }

    val isSelectionMode = selectedPhotoIds.isNotEmpty()
    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isDarkTheme = when (settingsViewModel.themePreference) {
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context, activeGroupId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                GroupStore.markGroupOpened(context, activeGroupId)
                val reloaded = GroupStore.getGroupById(context, activeGroupId)
                if (reloaded == null) {
                    (context as? ComponentActivity)?.finish()
                } else {
                    group = reloaded
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val title = group?.name ?: "Group"
    val selectedBox = group?.selectedBox

    val groupPhotos = remember(uiState.photos, selectedBox, uiState.boxIcons) {
        if (selectedBox.isNullOrBlank()) {
            emptyList()
        } else {
            PhotoSearchHelper.filterPhotosByTab(
                photos = uiState.photos,
                tab = selectedBox,
                boxIcons = uiState.boxIcons
            ).filter { GroupStore.isPhotoShownInGroups(context, it.id) }
                .sortedByDescending { it.date }
        }
    }

    val uniformSmallSize = IconButtonDefaults.smallContainerSize(
        IconButtonDefaults.IconButtonWidthOption.Uniform
    )

    PredictiveBackHandler(enabled = showQrOverlay) { progress ->
        try {
            progress.collect { }
            showQrOverlay = false
        } catch (_: CancellationException) {}
    }

    PredictiveBackHandler(enabled = !showQrOverlay && isSelectionMode) { progress ->
        try {
            progress.collect { }
            selectedPhotoIds = emptySet()
        } catch (_: CancellationException) {}
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                SmallFlexibleAppBar(
                    title = title,
                    onNavigationClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        backDispatcher?.onBackPressed()
                            ?: (context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
                            ?: (context as? ComponentActivity)?.finish()
                    },
                    scrollBehavior = scrollBehavior,
                    actions = {
                        val leadingShapes = IconButtonShapes(
                            shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                            pressedShape = RoundedCornerShape(10.dp)
                        )
                        val trailingShapes = IconButtonShapes(
                            shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp),
                            pressedShape = RoundedCornerShape(10.dp)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            M3IconButton(
                                onClick = { showQrOverlay = true },
                                icon = Icons.Rounded.QrCodeScanner,
                                contentDescription = "Group QR code",
                                containerSize = uniformSmallSize,
                                shapes = leadingShapes,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )

                            M3IconButton(
                                onClick = {
                                    val intent = Intent(context, AboutGroupActivity::class.java).apply {
                                        putExtra(GroupActivity.EXTRA_GROUP_ID, activeGroupId)
                                    }
                                    context.startActivity(intent)
                                },
                                icon = Icons.Rounded.Info,
                                contentDescription = "About group",
                                containerSize = uniformSmallSize,
                                shapes = trailingShapes,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                )
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) { innerPadding ->
            if (groupPhotos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    PremiumEmptyState(
                        icon = Icons.Rounded.Group
                    )
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(1),
                        state = gridState,
                        overscrollEffect = overscrollEffect,
                        contentPadding = PaddingValues(
                            top = innerPadding.calculateTopPadding() + 12.dp,
                            bottom = innerPadding.calculateBottomPadding() + if (isSelectionMode) 96.dp else 24.dp
                        ),
                        modifier = Modifier.fillMaxSize(),
                        verticalItemSpacing = 12.dp
                    ) {
                        items(
                            items = groupPhotos,
                            key = { it.id }
                        ) { photo ->
                            val isSelected = photo.id in selectedPhotoIds
                            val isExpanded = expandedPhotoId == photo.id && !isSelectionMode
                            val toggleSelection = {
                                selectedPhotoIds = if (isSelected) {
                                    selectedPhotoIds - photo.id
                                } else {
                                    selectedPhotoIds + photo.id
                                }
                            }

                            PhotoCard(
                                photo = photo,
                                isSelected = isSelected,
                                userBoxes = uiState.userBoxes,
                                boxIcons = uiState.boxIcons,
                                expandLocationIcon = settingsViewModel.expandLocationIcon,
                                expandLabelIcon = settingsViewModel.expandLabelIcon,
                                expandCalendarIcon = settingsViewModel.expandCalendarIcon,
                                showAddSnippetButton = false,
                                showSplitButton = false,
                                isExpanded = isExpanded,
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    expandedPhotoId = null
                                    toggleSelection()
                                },
                                onClick = {
                                    if (isSelectionMode) {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        toggleSelection()
                                    } else {
                                        expandedPhotoId = if (isExpanded) null else photo.id
                                    }
                                },
                                modifier = Modifier.adaptiveContentWidth()
                            )
                        }
                    }

                    Scrollbar(
                        state = gridState,
                        totalItemsCount = groupPhotos.size,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(
                                top = innerPadding.calculateTopPadding() + 8.dp,
                                bottom = innerPadding.calculateBottomPadding() + 8.dp,
                                end = 2.dp
                            )
                    )
                }
            }
        }

        // Bottom floating toolbar (Close + filled Share) shown during selection mode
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
                                selectedPhotoIds = emptySet()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close"
                            )
                        }
                    }

                    ActionTooltipBox(tooltip = "Share") { _ ->
                        FilledIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                showShareFormatDialog = true
                            },
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share"
                            )
                        }
                    }
                }
            }
        }

        // Scrim overlay with 9-sided cookie containing QR code
        AnimatedVisibility(
            visible = showQrOverlay,
            enter = Motion.fadeEnter(),
            exit = Motion.fadeExit(),
            modifier = Modifier.fillMaxSize()
        ) {
            val qrContent = remember(activeGroupId, title) {
                "snippets://group/$activeGroupId?name=${Uri.encode(title)}"
            }
            val qrForeground = MaterialTheme.colorScheme.onSurface.toArgb()
            val qrBitmap = remember(qrContent, qrForeground) {
                generateQrBitmap(
                    content = qrContent,
                    sizePx = 512,
                    foregroundColor = qrForeground
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showQrOverlay = false }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                ) {
                    Surface(
                        modifier = Modifier.size(260.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            qrBitmap?.let { bitmap ->
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "QR code for $title",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            val shareBitmap = generateQrBitmap(
                                content = qrContent,
                                sizePx = 768,
                                foregroundColor = AndroidColor.BLACK,
                                backgroundColor = AndroidColor.WHITE
                            )
                            if (shareBitmap != null) {
                                runCatching {
                                    val cacheDir = File(context.cacheDir, "images").apply { mkdirs() }
                                    val safeId = activeGroupId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                    val file = File(cacheDir, "group_qr_$safeId.png")
                                    FileOutputStream(file).use { out ->
                                        shareBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                                    }
                                    shareBitmap.recycle()
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_TEXT, "Join \"$title\" on Snippets")
                                        clipData = ClipData.newRawUri("", uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share QR code"))
                                }.onFailure {
                                    Toast.makeText(context, "Failed to share QR code", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Text(text = "Share")
                    }
                }
            }
        }
    }

    if (showShareFormatDialog) {
        val photosToShare = groupPhotos
            .filter { it.id in selectedPhotoIds }
            .map { it to it.snippets }
        SaveShareFormatDialog(
            isShare = true,
            requestKey = selectedPhotoIds,
            onConfirm = { format ->
                showShareFormatDialog = false
                selectedPhotoIds = emptySet()
                coroutineScope.launch {
                    PhotoCardExporter.shareMultipleCards(
                        context = context,
                        photosToShare = photosToShare,
                        isDark = isDarkTheme,
                        format = format
                    )
                }
            },
            onDismiss = { showShareFormatDialog = false }
        )
    }
}

private fun generateQrBitmap(
    content: String,
    sizePx: Int,
    foregroundColor: Int,
    backgroundColor: Int = AndroidColor.TRANSPARENT
): Bitmap? {
    return runCatching {
        val hints = mapOf(EncodeHintType.MARGIN to if (backgroundColor == AndroidColor.TRANSPARENT) 0 else 4)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val rowOffset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) foregroundColor else backgroundColor
            }
        }
        Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }.getOrNull()
}
