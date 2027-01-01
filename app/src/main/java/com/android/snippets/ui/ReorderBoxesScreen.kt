package com.android.snippets.ui

import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.android.snippets.logic.BoxManager
import com.android.snippets.ui.shapes.CookieIconSurface
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.theme.LocalHapticFeedbackEnabled
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.ln.android.snippets.R
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ReorderBoxesScreen(
    orderedBoxes: List<String>,
    userBoxes: List<String>,
    boxIcons: Map<String, String>,
    boxNames: Map<String, String> = emptyMap(),
    isLoaded: Boolean = true,
    onReorderFinished: (List<String>) -> Unit,
    onNavigateBack: () -> Unit
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val currentHapticEnabled by rememberUpdatedState(LocalHapticFeedbackEnabled.current)
    val scope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(lazyListState)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var localBoxes by remember { mutableStateOf(orderedBoxes) }
    var draggingBox by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var settlingBox by remember { mutableStateOf<String?>(null) }
    val settlingOffset = remember { Animatable(0f) }

    LaunchedEffect(orderedBoxes) {
        if (draggingBox == null && settlingBox == null && localBoxes != orderedBoxes) {
            localBoxes = orderedBoxes
        }
    }

    LaunchedEffect(draggingBox) {
        val activeBox = draggingBox ?: return@LaunchedEffect
        while (draggingBox == activeBox) {
            val layoutInfo = lazyListState.layoutInfo
            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeBox }
            if (itemInfo != null) {
                val viewportTop = layoutInfo.viewportStartOffset + layoutInfo.beforeContentPadding
                val viewportBottom = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
                val itemTop = itemInfo.offset + dragOffsetY
                val itemBottom = itemTop + itemInfo.size
                val scrollDelta = when {
                    itemTop < viewportTop -> (itemTop - viewportTop).coerceAtLeast(-24f)
                    itemBottom > viewportBottom -> (itemBottom - viewportBottom).coerceAtMost(24f)
                    else -> 0f
                }
                if (scrollDelta != 0f) {
                    val consumed = lazyListState.scrollBy(scrollDelta)
                    if (consumed != 0f) {
                        dragOffsetY += consumed
                    }
                }
            }
            withFrameNanos { }
        }
    }

    val currentBoxes by rememberUpdatedState(localBoxes)
    val currentUserBoxes by rememberUpdatedState(userBoxes)
    val currentBoxNames by rememberUpdatedState(boxNames)
    val currentOnReorderFinished by rememberUpdatedState(onReorderFinished)
    val settleSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()

    fun finishDrag(box: String, didSwap: Boolean, performEndHaptic: Boolean) {
        val releaseOffset = dragOffsetY
        draggingBox = null
        dragOffsetY = 0f
        if (didSwap) {
            currentOnReorderFinished(currentBoxes)
        }
        if (performEndHaptic) {
            haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
        }
        if (releaseOffset != 0f) {
            settlingBox = box
            scope.launch {
                settlingOffset.snapTo(releaseOffset)
                settlingOffset.animateTo(0f, settleSpec)
                if (settlingBox == box) {
                    settlingBox = null
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            SmallFlexibleAppBar(
                title = "Reorder",
                onNavigationClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onNavigateBack()
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        if (isLoaded && userBoxes.isEmpty()) {
            EmptyBoxState(
                modifier = Modifier.padding(innerPadding)
            )
        } else if (isLoaded) {
            LazyColumn(
                state = lazyListState,
                overscrollEffect = overscrollEffect,
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp,
                    start = 16.dp,
                    end = 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(
                    items = localBoxes,
                    key = { _, box -> box }
                ) { index, box ->
                    val isDragging = draggingBox == box
                    val isSettling = settlingBox == box
                    val displayName = remember(box, currentUserBoxes, currentBoxNames) {
                        BoxManager.getBoxDisplayName(box, currentUserBoxes, currentBoxNames)
                    }
                    val boxIcon = remember(box, boxIcons) {
                        BoxManager.getBoxIcon(
                            box = box,
                            editingBoxEmoji = null,
                            editingEmojiPreview = null,
                            boxIcons = boxIcons
                        )
                    }
                    val dragScale by animateFloatAsState(
                        targetValue = if (isDragging) 1.04f else 1f,
                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        label = "reorder_box_scale"
                    )

                    ExpressiveSegmentedListItem(
                        index = index,
                        count = localBoxes.size,
                        label = displayName,
                        leadingContent = {
                            CookieIconSurface(
                                size = 44.dp,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ) {
                                when (boxIcon) {
                                    is Int -> Icon(
                                        painter = painterResource(id = boxIcon),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    is String -> Text(
                                        text = boxIcon,
                                        style = (if (boxIcon.length > 3) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium).copy(
                                            fontFamily = LocalAppFontFamily.current
                                        ),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1
                                    )
                                }
                            }
                        },
                        trailingContent = {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .pointerInput(box) {
                                        var didSwap = false
                                        detectDragGestures(
                                            onDragStart = {
                                                didSwap = false
                                                settlingBox = null
                                                draggingBox = box
                                                dragOffsetY = 0f
                                                if (currentHapticEnabled) {
                                                    ViewCompat.performHapticFeedback(view, HapticFeedbackConstantsCompat.DRAG_START)
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                if (draggingBox != box) return@detectDragGestures
                                                dragOffsetY += dragAmount.y

                                                val list = currentBoxes
                                                val currentIndex = list.indexOf(box)
                                                if (currentIndex == -1) return@detectDragGestures

                                                val visibleItems = lazyListState.layoutInfo.visibleItemsInfo
                                                val currentItem = visibleItems.firstOrNull { it.key == box }
                                                    ?: return@detectDragGestures
                                                val draggedCenterY = currentItem.offset + dragOffsetY + (currentItem.size / 2f)

                                                val prevItem = visibleItems.firstOrNull { it.index == currentIndex - 1 }
                                                val nextItem = visibleItems.firstOrNull { it.index == currentIndex + 1 }

                                                val swapTargetIndex = when {
                                                    prevItem != null && draggedCenterY < (prevItem.offset + prevItem.size / 2f) -> currentIndex - 1
                                                    nextItem != null && draggedCenterY > (nextItem.offset + nextItem.size / 2f) -> currentIndex + 1
                                                    else -> -1
                                                }

                                                if (swapTargetIndex != -1) {
                                                    val targetItem = if (swapTargetIndex < currentIndex) prevItem!! else nextItem!!
                                                    val mutable = list.toMutableList()
                                                    val item = mutable.removeAt(currentIndex)
                                                    mutable.add(swapTargetIndex, item)
                                                    localBoxes = mutable
                                                    dragOffsetY += (currentItem.offset - targetItem.offset)
                                                    didSwap = true
                                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                                }
                                            },
                                            onDragEnd = {
                                                finishDrag(box = box, didSwap = didSwap, performEndHaptic = true)
                                            },
                                            onDragCancel = {
                                                finishDrag(box = box, didSwap = didSwap, performEndHaptic = false)
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_drag_handle),
                                    contentDescription = "Drag to reorder $displayName",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        },
                        selected = isDragging,
                        onClick = {},
                        modifier = (if (isDragging) {
                            Modifier
                        } else {
                            Modifier.animateItem(
                                placementSpec = MaterialTheme.motionScheme.fastSpatialSpec()
                            )
                        })
                            .adaptiveContentWidth()
                            .zIndex(if (isDragging || isSettling) 1f else 0f)
                            .graphicsLayer {
                                translationY = when {
                                    isDragging -> dragOffsetY
                                    isSettling -> settlingOffset.value
                                    else -> 0f
                                }
                                scaleX = dragScale
                                scaleY = dragScale
                            }
                    )
                }
            }
        }
    }
}
