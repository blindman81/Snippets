package com.android.snippets.ui.components

import android.os.SystemClock
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.theme.LocalHapticFeedbackEnabled
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Standard Jetpack Compose Scrollbar component.
 * Spec:
 * - thickness: 12.dp (touch fast-scroll standard)
 * - shape: RoundedCornerShape(6.dp)
 * - thumbLength: uniform 48.dp thumb height across all tabs
 * - works strictly through drag (tapping does not trigger jumps to top or bottom)
 * - smooth color transition between idle and active states
 */
@Composable
fun Scrollbar(
    state: LazyStaggeredGridState,
    totalItemsCount: Int,
    modifier: Modifier = Modifier,
    thickness: Dp = 12.dp,
    shape: Shape = RoundedCornerShape(6.dp),
    thumbLength: Dp = 48.dp,
    minThumbLength: Dp = thumbLength,
    thumbColorIdle: Color = MaterialTheme.colorScheme.primary,
    thumbColorActive: Color = MaterialTheme.colorScheme.primary,
    throttleWindowMs: Long = 16L,
    debounceMode: Boolean = false,
    debounceTimeoutMs: Long = 120L,
    isScrolled: Boolean? = null
) {
    if (totalItemsCount <= 0) return

    val coroutineScope = rememberCoroutineScope()
    val view = LocalView.current
    val currentHapticEnabled by rememberUpdatedState(LocalHapticFeedbackEnabled.current)
    var isDragging by remember { mutableStateOf(false) }
    var dragThumbOffsetY by remember { mutableFloatStateOf(0f) }
    var activeThumbHeightPx by remember { mutableFloatStateOf(0f) }
    var scrollJob by remember { mutableStateOf<Job?>(null) }
    var pendingJumpJob by remember { mutableStateOf<Job?>(null) }
    var lastJumpTimestamp by remember { mutableLongStateOf(0L) }

    val derivedIsScrolled by remember(state) {
        derivedStateOf {
            state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0
        }
    }
    val effectiveIsScrolled = isScrolled ?: derivedIsScrolled
    val isVisible = effectiveIsScrolled || isDragging || state.isScrollInProgress

    val alpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "scrollbarAlpha"
    )

    val thumbColor by animateColorAsState(
        targetValue = if (isDragging) thumbColorActive else thumbColorIdle,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "scrollbarThumbColor"
    )

    BoxWithConstraints(
        modifier = modifier
            .width(thickness + 12.dp)
            .graphicsLayer { this.alpha = alpha }
    ) {
        val trackHeightPx = constraints.maxHeight.toFloat()
        if (trackHeightPx <= 0f) return@BoxWithConstraints

        val density = LocalDensity.current
        val minThumbLengthPx = with(density) { minThumbLength.toPx() }
        val thicknessPx = with(density) { thickness.toPx() }

        val layoutInfo = state.layoutInfo
        val visibleItems = layoutInfo.visibleItemsInfo

        val maxBottomItem = visibleItems.maxByOrNull { it.offset.y + it.size.height }
        val isScrollable = state.canScrollForward || state.canScrollBackward ||
            totalItemsCount > visibleItems.size ||
            (maxBottomItem != null && (maxBottomItem.offset.y + maxBottomItem.size.height) > trackHeightPx)

        if (!isScrollable) return@BoxWithConstraints

        val avgItemHeight = if (visibleItems.isNotEmpty()) {
            visibleItems.sumOf { it.size.height }.toFloat() / visibleItems.size
        } else {
            100f
        }
        val uniformThumbHeightPx = with(density) { thumbLength.toPx() }
            .coerceIn(minThumbLengthPx, trackHeightPx)

        val thumbHeightPx = if (isDragging && activeThumbHeightPx > 0f) activeThumbHeightPx else uniformThumbHeightPx
        val maxThumbOffset = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)

        // When not dragging, compute thumb position from state
        val contentStart = layoutInfo.viewportStartOffset + layoutInfo.beforeContentPadding
        val contentEnd = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding

        val firstItem = visibleItems.firstOrNull { it.index == state.firstVisibleItemIndex }
            ?: visibleItems.minByOrNull { it.index }
        val lastItem = visibleItems.maxByOrNull { it.index }

        val firstItemHeight = (firstItem?.size?.height?.toFloat() ?: avgItemHeight).coerceAtLeast(1f)
        val firstItemOffset = if (firstItem != null) {
            (contentStart - firstItem.offset.y).toFloat().coerceAtLeast(0f)
        } else {
            state.firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
        }
        val itemsBefore = (firstItem?.index ?: state.firstVisibleItemIndex).coerceAtLeast(0)
        val startProgress = itemsBefore + (firstItemOffset / firstItemHeight)

        val lastItemHeight = (lastItem?.size?.height?.toFloat() ?: avgItemHeight).coerceAtLeast(1f)
        val lastItemBottom = if (lastItem != null) {
            (lastItem.offset.y + lastItem.size.height).toFloat()
        } else {
            contentEnd.toFloat()
        }
        val lastItemOffset = (lastItemBottom - contentEnd).coerceAtLeast(0f)
        val itemsAfter = ((totalItemsCount - 1) - (lastItem?.index ?: (totalItemsCount - 1))).coerceAtLeast(0)
        val endProgress = itemsAfter + (lastItemOffset / lastItemHeight)

        val totalProgress = startProgress + endProgress
        val rawProgress = if (totalProgress > 0f) (startProgress / totalProgress) else 0f
        val scrollProgress = when {
            !state.canScrollBackward -> 0f
            !state.canScrollForward -> 1f
            else -> rawProgress.coerceIn(0f, 1f)
        }

        val computedThumbOffsetY = scrollProgress * maxThumbOffset

        val currentTotalItemsCount by rememberUpdatedState(totalItemsCount)
        val currentTrackHeightPx by rememberUpdatedState(trackHeightPx)
        val currentUniformThumbHeightPx by rememberUpdatedState(uniformThumbHeightPx)
        val currentComputedThumbOffsetY by rememberUpdatedState(computedThumbOffsetY)
        val currentVisibleItemsCount by rememberUpdatedState(visibleItems.size)
        val currentAvgItemHeight by rememberUpdatedState(avgItemHeight)

        fun jumpToThumbOffset(targetThumbY: Float, maxOffset: Float, immediate: Boolean = false) {
            if (maxOffset <= 0f) return
            val fraction = (targetThumbY / maxOffset).coerceIn(0f, 1f)
            val maxScrollable = (currentTotalItemsCount - currentVisibleItemsCount).coerceAtLeast(1)

            fun doScroll() {
                scrollJob?.cancel()
                scrollJob = coroutineScope.launch {
                    try {
                        if (fraction <= 0.001f) {
                            state.scrollToItem(0, 0)
                        } else if (fraction >= 0.999f) {
                            state.scrollToItem((currentTotalItemsCount - 1).coerceAtLeast(0), 0)
                        } else {
                            val exactIndex = fraction * maxScrollable
                            val targetIndex = exactIndex.toInt().coerceIn(0, currentTotalItemsCount - 1)
                            val itemFraction = exactIndex - targetIndex
                            val targetOffsetPx = (itemFraction * currentAvgItemHeight).toInt()
                            state.scrollToItem(targetIndex, targetOffsetPx)
                        }
                    } catch (_: Exception) {}
                }
            }

            if (immediate) {
                pendingJumpJob?.cancel()
                pendingJumpJob = null
                lastJumpTimestamp = SystemClock.uptimeMillis()
                doScroll()
                return
            }

            if (debounceMode) {
                pendingJumpJob?.cancel()
                pendingJumpJob = coroutineScope.launch {
                    delay(debounceTimeoutMs)
                    lastJumpTimestamp = SystemClock.uptimeMillis()
                    doScroll()
                }
                return
            }

            if (throttleWindowMs <= 0L) {
                pendingJumpJob?.cancel()
                pendingJumpJob = null
                lastJumpTimestamp = SystemClock.uptimeMillis()
                doScroll()
                return
            }

            val now = SystemClock.uptimeMillis()
            val elapsed = now - lastJumpTimestamp

            if (elapsed >= throttleWindowMs) {
                pendingJumpJob?.cancel()
                pendingJumpJob = null
                lastJumpTimestamp = now
                doScroll()
            } else {
                pendingJumpJob?.cancel()
                pendingJumpJob = coroutineScope.launch {
                    delay(throttleWindowMs - elapsed)
                    lastJumpTimestamp = SystemClock.uptimeMillis()
                    doScroll()
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state, isVisible) {
                    if (!isVisible) return@pointerInput
                    var dragOffsetWithinThumb = thumbHeightPx / 2f
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            if (currentHapticEnabled) {
                                ViewCompat.performHapticFeedback(view, HapticFeedbackConstantsCompat.DRAG_START)
                            }
                            activeThumbHeightPx = currentUniformThumbHeightPx
                            val maxOffset = (currentTrackHeightPx - activeThumbHeightPx).coerceAtLeast(0f)
                            val currentTop = currentComputedThumbOffsetY
                            val currentBottom = currentTop + activeThumbHeightPx
                            val isTouchOnThumb = offset.y in currentTop..currentBottom
                            dragOffsetWithinThumb = if (isTouchOnThumb) {
                                offset.y - currentTop
                            } else {
                                activeThumbHeightPx / 2f
                            }
                            val initialThumbY = (offset.y - dragOffsetWithinThumb).coerceIn(0f, maxOffset)
                            dragThumbOffsetY = initialThumbY

                            if (maxOffset > 0f && !isTouchOnThumb) {
                                jumpToThumbOffset(initialThumbY, maxOffset, immediate = true)
                            }
                        },
                        onDragEnd = {
                            isDragging = false
                            val maxOffset = (currentTrackHeightPx - activeThumbHeightPx).coerceAtLeast(0f)
                            if (maxOffset > 0f) {
                                jumpToThumbOffset(dragThumbOffsetY.coerceIn(0f, maxOffset), maxOffset, immediate = true)
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            pendingJumpJob?.cancel()
                            pendingJumpJob = null
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val maxOffset = (currentTrackHeightPx - activeThumbHeightPx).coerceAtLeast(0f)
                            if (maxOffset > 0f) {
                                val prevThumbY = dragThumbOffsetY
                                val newThumbY = (prevThumbY + dragAmount).coerceIn(0f, maxOffset)
                                dragThumbOffsetY = newThumbY

                                val effectiveThumbDelta = newThumbY - prevThumbY
                                if (effectiveThumbDelta != 0f) {
                                    if (newThumbY <= 0f) {
                                        jumpToThumbOffset(0f, maxOffset)
                                    } else if (newThumbY >= maxOffset) {
                                        jumpToThumbOffset(maxOffset, maxOffset)
                                    } else {
                                        val maxScrollableItems = (currentTotalItemsCount - currentVisibleItemsCount).coerceAtLeast(1)
                                        val totalContentPx = maxScrollableItems * currentAvgItemHeight
                                        val scrollRatio = totalContentPx / maxOffset
                                        val deltaContentPx = effectiveThumbDelta * scrollRatio
                                        val jumpThresholdPx = (currentTrackHeightPx * 1.0f).coerceAtLeast(1000f)

                                        if (debounceMode || abs(deltaContentPx) > jumpThresholdPx || scrollJob?.isActive == true) {
                                            jumpToThumbOffset(newThumbY, maxOffset)
                                        } else {
                                            state.dispatchRawDelta(deltaContentPx)
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
        ) {
            if (alpha > 0.001f) {
                val drawThumbOffsetY = if (isDragging) {
                    dragThumbOffsetY.coerceIn(0f, maxThumbOffset)
                } else {
                    computedThumbOffsetY
                }
                val x = size.width - thicknessPx
                drawRoundRect(
                    color = thumbColor.copy(alpha = thumbColor.alpha * alpha),
                    topLeft = Offset(x = x, y = drawThumbOffsetY),
                    size = Size(width = thicknessPx, height = thumbHeightPx),
                    cornerRadius = CornerRadius(thicknessPx / 2f, thicknessPx / 2f)
                )
            }
        }

    }
}

