package com.android.snippets.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.android.snippets.logic.BoxManager
import com.android.snippets.ui.components.AppBar
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.shapes.CookieShape
import com.android.snippets.ui.theme.GoogleSansFlexRound
import com.ln.android.snippets.R
import kotlinx.coroutines.launch

@Composable
fun ReorderBoxesScreen(
    orderedBoxes: List<String>,
    userBoxes: List<String>,
    boxIcons: Map<String, String>,
    isLoaded: Boolean = true,
    onReorderFinished: (List<String>) -> Unit,
    onNavigateBack: () -> Unit
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0
        }
    }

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
    val currentOnReorderFinished by rememberUpdatedState(onReorderFinished)
    val settleSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    fun finishDrag(box: String, didSwap: Boolean, performEndHaptic: Boolean) {
        val releaseOffset = dragOffsetY
        draggingBox = null
        dragOffsetY = 0f
        if (didSwap) {
            currentOnReorderFinished(currentBoxes)
        }
        if (performEndHaptic) {
            view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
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
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            AppBar(
                title = "Reorder",
                onNavigationClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
                    onNavigateBack()
                },
                navigationIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                isSpinning = true,
                isScrolled = isScrolled,
                leftAlignTitle = true,
                showDividerOnScroll = false,
                scrolledColor = MaterialTheme.colorScheme.surfaceContainerHighest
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
                modifier = Modifier.fillMaxSize(),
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
                val displayName = remember(box, currentUserBoxes) {
                    BoxManager.getBoxDisplayName(box, currentUserBoxes)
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
                    targetValue = if (isDragging) 1.02f else 1f,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "reorder_box_scale"
                )

                ExpressiveSegmentedListItem(
                    index = index,
                    count = localBoxes.size,
                    label = displayName,
                    leadingContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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
                                                val startHaptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                    HapticFeedbackConstants.DRAG_START
                                                } else {
                                                    HapticFeedbackConstants.LONG_PRESS
                                                }
                                                view.performHapticFeedback(startHaptic)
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
                                                    val tickHaptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                        HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                                                    } else {
                                                        HapticFeedbackConstants.CLOCK_TICK
                                                    }
                                                    view.performHapticFeedback(tickHaptic)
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

                            Surface(
                                shape = CookieShape,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (boxIcon) {
                                        is ImageVector -> Icon(
                                            imageVector = boxIcon,
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp),
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                        is Int -> Icon(
                                            painter = painterResource(id = boxIcon),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp),
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                        is String -> Text(
                                            text = boxIcon,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFamily = GoogleSansFlexRound,
                                                fontSize = if (boxIcon.length > 3) 12.sp else 16.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    },
                    selected = isDragging,
                    selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    selectedContentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = {},
                    modifier = (if (isDragging) Modifier else Modifier.animateItem())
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
