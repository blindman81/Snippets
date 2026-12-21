package com.android.snippets.ui.util

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.carousel.CarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Shared Material 3 Expressive motion transitions backed by [MaterialTheme.motionScheme].
 */
object Motion {

    @Composable
    fun slideUpEnter(): EnterTransition =
        slideInVertically(
            initialOffsetY = { it },
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
        ) + scaleIn(
            initialScale = 0.92f,
            transformOrigin = TransformOrigin(0.5f, 1f),
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
        ) + fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec())

    @Composable
    fun slideDownExit(): ExitTransition =
        slideOutVertically(
            targetOffsetY = { it },
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()
        ) + scaleOut(
            targetScale = 0.92f,
            transformOrigin = TransformOrigin(0.5f, 1f),
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()
        ) + fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec())

    @Composable
    fun fadeEnter(): EnterTransition =
        fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec())

    @Composable
    fun fadeExit(): ExitTransition =
        fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec())

    @Composable
    fun scaleFadeEnter(initialScale: Float = 0.85f): EnterTransition =
        fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()) +
            scaleIn(
                initialScale = initialScale,
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
            )

    @Composable
    fun fastScaleFadeExit(targetScale: Float = 0.8f): ExitTransition =
        fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()) +
            scaleOut(
                targetScale = targetScale,
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()
            )

    @Composable
    fun horizontalChipExpandEnter(expandFrom: Alignment.Horizontal = Alignment.Start): EnterTransition =
        expandHorizontally(
            expandFrom = expandFrom,
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
        ) + fadeIn(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec())

    @Composable
    fun horizontalChipShrinkExit(shrinkTowards: Alignment.Horizontal = Alignment.Start): ExitTransition =
        shrinkHorizontally(
            shrinkTowards = shrinkTowards,
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
        ) + fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec())
}

/**
 * Elastic [OverscrollEffect] along [orientation] backed by Material 3 Expressive springs.
 */
class SpringOverscrollEffect(
    private val orientation: Orientation,
    private val scope: CoroutineScope,
    private val canScrollBackward: () -> Boolean,
    private val canScrollForward: () -> Boolean,
    private val maxOverscrollPx: Float,
    private val maxFlingVelocityPx: Float,
    private val animationSpec: FiniteAnimationSpec<Float>,
    private val maxStretchScale: Float = 0f
) : OverscrollEffect {
    private val overscrollOffset = Animatable(0f)
    private val resistance = 0.45f
    private var pendingOffset = 0f
    private var hasPendingDragOffset = false
    private var snapJob: Job? = null
    private var releaseJob: Job? = null

    private fun Offset.axis(): Float = if (orientation == Orientation.Horizontal) x else y
    private fun Velocity.axis(): Float = if (orientation == Orientation.Horizontal) x else y
    private fun axisOffset(value: Float): Offset =
        if (orientation == Orientation.Horizontal) Offset(value, 0f) else Offset(0f, value)

    private fun snapOverscroll(target: Float) {
        pendingOffset = target
        hasPendingDragOffset = true
        releaseJob?.cancel()
        releaseJob = null
        snapJob?.cancel()
        snapJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            overscrollOffset.snapTo(target)
        }
    }

    private fun launchSpringRelease(startOffset: Float, initialVelocity: Float): Job {
        releaseJob?.cancel()
        val job = scope.launch {
            if (overscrollOffset.value != startOffset) {
                overscrollOffset.snapTo(startOffset)
            }
            overscrollOffset.animateTo(
                targetValue = 0f,
                initialVelocity = initialVelocity,
                animationSpec = animationSpec
            )
        }
        releaseJob = job
        return job
    }

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset
    ): Offset {
        if (source != NestedScrollSource.UserInput) {
            return performScroll(delta)
        }

        if (!hasPendingDragOffset) {
            val currentOffset = overscrollOffset.value
            if (abs(currentOffset) <= 0.5f && (currentOffset != 0f || releaseJob?.isActive == true)) {
                snapOverscroll(0f)
            } else {
                pendingOffset = currentOffset
            }
        }

        val axisDelta = delta.axis()
        val current = pendingOffset
        val sameDirection = sign(axisDelta) == sign(current)
        val consumedByPreScroll = if (abs(current) > 0.5f && axisDelta != 0f && !sameDirection) {
            val nextValue = current + axisDelta * resistance
            if (sign(current) != sign(nextValue)) {
                snapOverscroll(0f)
                axisOffset(-current / resistance)
            } else {
                snapOverscroll(nextValue)
                axisOffset(axisDelta)
            }
        } else {
            Offset.Zero
        }

        val leftForScroll = delta - consumedByPreScroll
        val consumedByScroll = performScroll(leftForScroll)
        val overscrollDelta = (leftForScroll - consumedByScroll).axis()

        if (abs(overscrollDelta) > 0.5f) {
            val damping = 1f - (abs(pendingOffset) / maxOverscrollPx).coerceIn(0f, 0.85f)
            val target = (pendingOffset + overscrollDelta * resistance * damping)
                .coerceIn(-maxOverscrollPx, maxOverscrollPx)
            snapOverscroll(target)
        }
        return consumedByPreScroll + consumedByScroll
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity
    ) {
        snapJob?.cancel()
        snapJob = null
        val rawStartOffset = if (hasPendingDragOffset) pendingOffset else overscrollOffset.value
        val startOffset = if (abs(rawStartOffset) <= 0.5f) 0f else rawStartOffset
        hasPendingDragOffset = false
        pendingOffset = 0f

        if (startOffset == 0f && (rawStartOffset != 0f || releaseJob?.isActive == true)) {
            releaseJob?.cancel()
            releaseJob = null
            overscrollOffset.snapTo(0f)
        }

        val axisVelocity = velocity.axis()
        if (startOffset != 0f) {
            val flingingIntoContent = axisVelocity != 0f && sign(axisVelocity) != sign(startOffset)
            if (flingingIntoContent) {
                launchSpringRelease(startOffset, 0f)
            } else {
                var releaseStarted = false
                try {
                    // Already overscrolled at the boundary: release immediately without waiting on fling decay.
                    performFling(Velocity.Zero)
                    val initialVelocity = if (sign(axisVelocity) == sign(startOffset)) {
                        (axisVelocity * resistance).coerceIn(-maxFlingVelocityPx, maxFlingVelocityPx)
                    } else {
                        0f
                    }
                    releaseStarted = true
                    launchSpringRelease(startOffset, initialVelocity).join()
                } finally {
                    if (!releaseStarted) {
                        launchSpringRelease(startOffset, 0f)
                    }
                }
                return
            }
        }

        val consumed = performFling(velocity)
        val remaining = (velocity - consumed).axis()

        val pushingPastStart = !canScrollBackward() && remaining > 100f
        val pushingPastEnd = !canScrollForward() && remaining < -100f
        if (pushingPastStart || pushingPastEnd) {
            val initialVelocity = (remaining * resistance)
                .coerceIn(-maxFlingVelocityPx, maxFlingVelocityPx)
            launchSpringRelease(overscrollOffset.value, initialVelocity).join()
        }
    }

    override val isInProgress: Boolean
        get() = overscrollOffset.value != 0f || overscrollOffset.isRunning

    override val node: DelegatableNode = object : Modifier.Node(), LayoutModifierNode {
        override fun MeasureScope.measure(
            measurable: Measurable,
            constraints: Constraints
        ): MeasureResult {
            val placeable = measurable.measure(constraints)
            return layout(placeable.width, placeable.height) {
                val offset = overscrollOffset.value
                if (offset == 0f) {
                    placeable.placeRelative(0, 0)
                } else {
                    val axisSizePx = if (orientation == Orientation.Horizontal) {
                        placeable.width
                    } else {
                        placeable.height
                    }.coerceAtLeast(1).toFloat()
                    val stretchRatio = if (maxStretchScale > 0f) {
                        (abs(offset) / axisSizePx).coerceIn(0f, maxStretchScale)
                    } else {
                        0f
                    }
                    placeable.placeRelativeWithLayer(0, 0) {
                        if (orientation == Orientation.Horizontal) {
                            translationX = offset
                            if (stretchRatio > 0f) {
                                scaleX = 1f + stretchRatio
                                transformOrigin = TransformOrigin(if (offset >= 0f) 0f else 1f, 0.5f)
                            }
                        } else {
                            translationY = offset
                            if (stretchRatio > 0f) {
                                scaleY = 1f + stretchRatio
                                transformOrigin = TransformOrigin(0.5f, if (offset >= 0f) 0f else 1f)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberSpringOverscrollEffect(
    orientation: Orientation,
    stateKey: Any,
    canScrollBackward: () -> Boolean,
    canScrollForward: () -> Boolean,
    maxOverscroll: Dp,
    maxStretchScale: Float,
    animationSpec: FiniteAnimationSpec<Float> = MaterialTheme.motionScheme.defaultSpatialSpec()
): OverscrollEffect {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxOverscrollPx = with(density) { maxOverscroll.toPx() }
    val maxFlingVelocityPx = with(density) { 1200.dp.toPx() }
    return remember(orientation, scope, stateKey, maxOverscrollPx, maxFlingVelocityPx, animationSpec, maxStretchScale) {
        SpringOverscrollEffect(
            orientation = orientation,
            scope = scope,
            canScrollBackward = canScrollBackward,
            canScrollForward = canScrollForward,
            maxOverscrollPx = maxOverscrollPx,
            maxFlingVelocityPx = maxFlingVelocityPx,
            animationSpec = animationSpec,
            maxStretchScale = maxStretchScale
        )
    }
}

@Composable
fun rememberSpringHorizontalOverscrollEffect(
    pagerState: PagerState,
    maxOverscroll: Dp = 80.dp,
    maxStretchScale: Float = 0f
): OverscrollEffect = rememberSpringOverscrollEffect(
    orientation = Orientation.Horizontal,
    stateKey = pagerState,
    canScrollBackward = { pagerState.canScrollBackward },
    canScrollForward = { pagerState.canScrollForward },
    maxOverscroll = maxOverscroll,
    maxStretchScale = maxStretchScale
)

@Composable
fun rememberSpringVerticalOverscrollEffect(
    pagerState: PagerState,
    maxOverscroll: Dp = 80.dp,
    maxStretchScale: Float = 0f
): OverscrollEffect = rememberSpringOverscrollEffect(
    orientation = Orientation.Vertical,
    stateKey = pagerState,
    canScrollBackward = { pagerState.canScrollBackward },
    canScrollForward = { pagerState.canScrollForward },
    maxOverscroll = maxOverscroll,
    maxStretchScale = maxStretchScale
)

@Composable
fun rememberSpringHorizontalOverscrollEffect(
    scrollState: ScrollState,
    maxOverscroll: Dp = 48.dp,
    maxStretchScale: Float = 0f
): OverscrollEffect = rememberSpringOverscrollEffect(
    orientation = Orientation.Horizontal,
    stateKey = scrollState,
    canScrollBackward = { scrollState.canScrollBackward },
    canScrollForward = { scrollState.canScrollForward },
    maxOverscroll = maxOverscroll,
    maxStretchScale = maxStretchScale
)

@Composable
fun rememberSpringHorizontalOverscrollEffect(
    lazyListState: LazyListState,
    maxOverscroll: Dp = 64.dp,
    maxStretchScale: Float = 0f
): OverscrollEffect = rememberSpringOverscrollEffect(
    orientation = Orientation.Horizontal,
    stateKey = lazyListState,
    canScrollBackward = { lazyListState.canScrollBackward },
    canScrollForward = { lazyListState.canScrollForward },
    maxOverscroll = maxOverscroll,
    maxStretchScale = maxStretchScale
)

@Composable
fun rememberSpringVerticalOverscrollEffect(
    scrollState: ScrollState,
    maxOverscroll: Dp = 72.dp,
    maxStretchScale: Float = 0f
): OverscrollEffect = rememberSpringOverscrollEffect(
    orientation = Orientation.Vertical,
    stateKey = scrollState,
    canScrollBackward = { scrollState.canScrollBackward },
    canScrollForward = { scrollState.canScrollForward },
    maxOverscroll = maxOverscroll,
    maxStretchScale = maxStretchScale
)

@Composable
fun rememberSpringVerticalOverscrollEffect(
    lazyListState: LazyListState,
    maxOverscroll: Dp = 72.dp,
    maxStretchScale: Float = 0f
): OverscrollEffect = rememberSpringOverscrollEffect(
    orientation = Orientation.Vertical,
    stateKey = lazyListState,
    canScrollBackward = { lazyListState.canScrollBackward },
    canScrollForward = { lazyListState.canScrollForward },
    maxOverscroll = maxOverscroll,
    maxStretchScale = maxStretchScale
)

@Composable
fun rememberSpringVerticalOverscrollEffect(
    staggeredGridState: LazyStaggeredGridState,
    maxOverscroll: Dp = 72.dp,
    maxStretchScale: Float = 0f
): OverscrollEffect = rememberSpringOverscrollEffect(
    orientation = Orientation.Vertical,
    stateKey = staggeredGridState,
    canScrollBackward = { staggeredGridState.canScrollBackward },
    canScrollForward = { staggeredGridState.canScrollForward },
    maxOverscroll = maxOverscroll,
    maxStretchScale = maxStretchScale
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberSpringHorizontalOverscrollEffect(
    carouselState: CarouselState,
    maxOverscroll: Dp = 64.dp,
    maxStretchScale: Float = 0f
): OverscrollEffect = rememberSpringOverscrollEffect(
    orientation = Orientation.Horizontal,
    stateKey = carouselState,
    canScrollBackward = { carouselState.canScrollBackward },
    canScrollForward = { carouselState.canScrollForward },
    maxOverscroll = maxOverscroll,
    maxStretchScale = maxStretchScale
)
