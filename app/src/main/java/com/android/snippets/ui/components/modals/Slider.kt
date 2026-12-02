package com.android.snippets.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.android.snippets.ui.theme.GoogleSansFlexRound
import com.android.snippets.ui.util.CookieTiltController
import com.android.snippets.ui.util.HazeBlurController
import com.android.snippets.ui.util.Motion
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val MAX_RATING = 5
private val SliderTrackWidth = 40.dp // Material 3 Expressive Size M track thickness
private val SliderBarHeight = 354.dp
private val SliderOuterCornerRadius = SliderTrackWidth / 2 // Full pill rounding on outer ends (20dp)
private val SliderInnerCornerRadius = 2.dp
private val SliderHandleWidth = 44.dp // Material 3 Expressive Size M handle length
private val SliderHandleRestingThickness = 4.dp
private val SliderHandleActiveThickness = 2.dp
private val SliderHandleGap = 6.dp
private val SliderStopIndicatorSize = 10.dp
private val SliderValueIndicatorGap = 12.dp
private val SliderVerticalPadding = 24.dp
private val SliderTouchWidth = 68.dp
private val ValueIndicatorSlotWidth = 64.dp
private val ValueIndicatorSlotHeight = 44.dp

/**
 * Fullscreen modal rating slider overlay using the frosted Haze vertical slider base
 * sized to Material 3 Expressive M (40dp track, 44dp handle, 20dp pill outer corners) with
 * discrete stop indicators (0..5) and a floating value indicator pill.
 */
@Composable
fun Slider(
    initialRating: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    hazeState: HazeState? = LocalHazeState.current
) {
    val view = LocalView.current
    var rating by remember { mutableIntStateOf(initialRating.coerceIn(0, MAX_RATING)) }
    val coroutineScope = rememberCoroutineScope()

    var isDismissing by remember { mutableStateOf(false) }
    val visibleState = remember {
        MutableTransitionState(false).apply { targetState = true }
    }
    val scrimAlpha = remember { Animatable(0f) }

    DisposableEffect(Unit) {
        CookieTiltController.beginTiltModalFocus()
        onDispose {
            CookieTiltController.endTiltModalFocus()
        }
    }

    LaunchedEffect(Unit) {
        scrimAlpha.animateTo(1f, animationSpec = Motion.StandardFade)
    }

    val closeAndConfirm: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            visibleState.targetState = false
            coroutineScope.launch {
                scrimAlpha.animateTo(0f, animationSpec = Motion.StandardFade)
            }
            coroutineScope.launch {
                snapshotFlow { visibleState.isIdle && !visibleState.currentState }
                    .first { it }
                onConfirm(rating)
            }
        }
    }

    val closeAndDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            visibleState.targetState = false
            coroutineScope.launch {
                scrimAlpha.animateTo(0f, animationSpec = Motion.StandardFade)
            }
            coroutineScope.launch {
                snapshotFlow { visibleState.isIdle && !visibleState.currentState }
                    .first { it }
                onDismiss()
            }
        }
    }

    PredictiveBackHandler(enabled = !isDismissing) { progress ->
        try {
            progress.collect { }
            closeAndDismiss()
        } catch (_: kotlinx.coroutines.CancellationException) {
            // The gesture was cancelled, so keep the slider open.
        }
    }

    fun updateRating(newRating: Int) {
        val target = newRating.coerceIn(0, MAX_RATING)
        if (target != rating) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            rating = target
        }
    }

    // Fullscreen in-tree overlay spanning true edge-to-edge behind status bar & navigation bar
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(999f),
        contentAlignment = Alignment.Center
    ) {
        val scrimHazeStyle = remember {
            HazeStyle(
                tint = HazeTint(Color.Black.copy(alpha = 0.20f)),
                blurRadius = 24.dp,
                noiseFactor = HazeDefaults.noiseFactor
            )
        }

        val isHazeActive = hazeState != null && HazeBlurController.isHazeEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val scrimModifier = if (isHazeActive && hazeState != null) {
            Modifier
                .background(Color.Black.copy(alpha = 0.16f * scrimAlpha.value))
                .hazeEffect(state = hazeState, style = scrimHazeStyle) {
                    alpha = scrimAlpha.value
                    forceInvalidateOnPreDraw = true
                }
        } else {
            Modifier.background(Color.Black.copy(alpha = 0.32f * scrimAlpha.value))
        }

        // Fullscreen scrim with Haze backdrop blur; tapping outside confirms the selected rating
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(scrimModifier)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { closeAndConfirm() }
                )
        )

        CapturedAnimatedVisibility(
            visibleState = visibleState,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = Motion.DialogSlideEnter
            ) + fadeIn(animationSpec = Motion.StandardFade),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = Motion.DialogSlideExit
            ) + fadeOut(animationSpec = Motion.FastFade)
        ) {
            RatingSliderBarVertical(
                rating = rating,
                isDismissing = isDismissing,
                hazeState = hazeState,
                onRatingChange = ::updateRating
            )
        }
    }
}

/**
 * Vertical Size-M rating slider with frosted glass Haze blur, discrete stop indicators,
 * and a floating Material 3 value indicator pill.
 *
 * Oriented 0 to 5 from bottom to top (0 at the bottom, 5 at the top).
 */
@Composable
private fun RatingSliderBarVertical(
    rating: Int,
    isDismissing: Boolean,
    hazeState: HazeState?,
    onRatingChange: (Int) -> Unit
) {
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    var isInteracting by remember { mutableStateOf(false) }
    var holdValueIndicator by remember { mutableStateOf(false) }

    LaunchedEffect(isInteracting, isDismissing) {
        if (isDismissing) {
            holdValueIndicator = false
        } else if (isInteracting) {
            holdValueIndicator = true
        } else if (holdValueIndicator) {
            delay(650)
            holdValueIndicator = false
        }
    }

    val barHeightPx = with(density) { SliderBarHeight.toPx() }
    val outerCornerPx = with(density) { SliderOuterCornerRadius.toPx() }
    val restingHandleHalfPx = with(density) { (SliderHandleRestingThickness / 2).toPx() }
    val handleSpacingPx = with(density) { SliderHandleGap.toPx() }
    val stopRadiusPx = with(density) { (SliderStopIndicatorSize / 2).toPx() }
    val verticalPaddingPx = with(density) { SliderVerticalPadding.toPx() }
    val valueSlotHeightPx = with(density) { ValueIndicatorSlotHeight.toPx() }
    val valueSlotWidthPx = with(density) { ValueIndicatorSlotWidth.toPx() }
    val handleHalfWidthPx = with(density) { (SliderHandleWidth / 2).toPx() }
    val valueIndicatorGapPx = with(density) { SliderValueIndicatorGap.toPx() }

    val handleThickness by animateDpAsState(
        targetValue = if (isInteracting) SliderHandleActiveThickness else SliderHandleRestingThickness,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "slider_handle_thickness"
    )
    val handleThicknessPx = with(density) { handleThickness.toPx() }
    val gapFromCenterPx = handleThicknessPx / 2f + handleSpacingPx

    val trackStopBottomY = barHeightPx - outerCornerPx
    val trackStopTopY = outerCornerPx

    val targetHandleCenterY = when (rating) {
        0 -> barHeightPx - restingHandleHalfPx
        MAX_RATING -> restingHandleHalfPx
        else -> lerpFloat(trackStopBottomY, trackStopTopY, rating / MAX_RATING.toFloat())
    }

    val animatedHandleCenterY by animateFloatAsState(
        targetValue = targetHandleCenterY,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "slider_handle_center_y"
    )

    val unselectedShape = RoundedCornerShape(
        topStart = SliderOuterCornerRadius,
        topEnd = SliderOuterCornerRadius,
        bottomStart = SliderInnerCornerRadius,
        bottomEnd = SliderInnerCornerRadius
    )

    val selectedShape = RoundedCornerShape(
        topStart = SliderInnerCornerRadius,
        topEnd = SliderInnerCornerRadius,
        bottomStart = SliderOuterCornerRadius,
        bottomEnd = SliderOuterCornerRadius
    )

    fun calculateRatingFromY(y: Float, totalHeight: Float): Int {
        val usableSpan = totalHeight - outerCornerPx * 2f
        if (usableSpan <= 0f) return 0
        val fractionFromBottom = ((totalHeight - outerCornerPx - y) / usableSpan).coerceIn(0f, 1f)
        return (fractionFromBottom * MAX_RATING).roundToInt().coerceIn(0, MAX_RATING)
    }

    // Symmetric outer container keeps the slider bar dead-center on screen without clipping
    // the value indicator, while only the inner slider bar captures touch gestures.
    val outerWidth = SliderHandleWidth + (SliderValueIndicatorGap + ValueIndicatorSlotWidth) * 2
    val outerWidthPx = with(density) { outerWidth.toPx() }
    val outerHeight = SliderBarHeight + SliderVerticalPadding * 2

    Box(
        modifier = Modifier
            .width(outerWidth)
            .height(outerHeight),
        contentAlignment = Alignment.Center
    ) {
        // Centered vertical slider track + handle + stop indicators
        Box(
            modifier = Modifier
                .width(SliderTouchWidth)
                .height(SliderBarHeight)
                .testTag("orientation")
                .semantics {
                    stateDescription = "$rating out of $MAX_RATING"
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = rating.toFloat(),
                        range = 0f..MAX_RATING.toFloat(),
                        steps = MAX_RATING - 1
                    )
                    setProgress { target ->
                        onRatingChange(target.roundToInt())
                        true
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        isInteracting = true
                        onRatingChange(calculateRatingFromY(down.position.y, size.height.toFloat()))
                        var pointerId = down.id
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                    ?: event.changes.firstOrNull { it.pressed }
                                if (change == null || !change.pressed) {
                                    break
                                }
                                pointerId = change.id
                                change.consume()
                                onRatingChange(
                                    calculateRatingFromY(change.position.y, size.height.toFloat())
                                )
                            }
                        } finally {
                            isInteracting = false
                        }
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            val sliderColors = SliderDefaults.colors()
            val unselectedHeightPx = (animatedHandleCenterY - gapFromCenterPx).coerceAtLeast(0f)
            val selectedTopPx = (animatedHandleCenterY + gapFromCenterPx).coerceAtMost(barHeightPx)
            val selectedHeightPx = (barHeightPx - selectedTopPx).coerceAtLeast(0f)

            // Unselected Segment at the TOP
            if (unselectedHeightPx > outerCornerPx) {
                val unselectedHeightDp = with(density) { unselectedHeightPx.toDp() }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .width(SliderTrackWidth)
                        .height(unselectedHeightDp)
                        .hazeTrackModifier(
                            shape = unselectedShape,
                            color = sliderColors.inactiveTrackColor,
                            tintAlpha = 0.55f,
                            blurRadius = 28.dp,
                            hazeState = hazeState
                        )
                )
            }

            // Selected Segment at the BOTTOM
            if (selectedHeightPx > outerCornerPx) {
                val selectedHeightDp = with(density) { selectedHeightPx.toDp() }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset { IntOffset(0, selectedTopPx.roundToInt()) }
                        .width(SliderTrackWidth)
                        .height(selectedHeightDp)
                        .hazeTrackModifier(
                            shape = selectedShape,
                            color = sliderColors.activeTrackColor,
                            tintAlpha = 0.65f,
                            blurRadius = 28.dp,
                            hazeState = hazeState
                        )
                )
            }

            // Discrete Stop Indicators along the track (0..5) using M3 SliderDefaults colors
            val activeStopColor = sliderColors.activeTickColor
            val inactiveStopColor = sliderColors.inactiveTickColor
            Canvas(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(SliderTrackWidth)
                    .height(SliderBarHeight)
            ) {
                val gapTop = animatedHandleCenterY - gapFromCenterPx - stopRadiusPx
                val gapBottom = animatedHandleCenterY + gapFromCenterPx + stopRadiusPx

                for (step in 0..MAX_RATING) {
                    val stopY = lerpFloat(
                        trackStopBottomY,
                        trackStopTopY,
                        step / MAX_RATING.toFloat()
                    )
                    val isCoveredByHandle = stopY in gapTop..gapBottom
                    val isAtBottomEnd = step == 0 && animatedHandleCenterY >= trackStopBottomY - gapFromCenterPx
                    val isAtTopEnd = step == MAX_RATING && animatedHandleCenterY <= trackStopTopY + gapFromCenterPx
                    if (isCoveredByHandle || isAtBottomEnd || isAtTopEnd) {
                        continue
                    }

                    val dotColor = when {
                        stopY >= selectedTopPx + stopRadiusPx && selectedHeightPx > outerCornerPx -> activeStopColor
                        stopY <= unselectedHeightPx - stopRadiusPx && unselectedHeightPx > outerCornerPx -> inactiveStopColor
                        else -> continue
                    }

                    drawCircle(
                        color = dotColor,
                        radius = stopRadiusPx,
                        center = Offset(center.x, stopY)
                    )
                }
            }

            // Drag Handle (Size M: 44dp wide, 4dp resting -> 2dp active)
            val handleTopPx = animatedHandleCenterY - handleThicknessPx / 2f
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, handleTopPx.roundToInt()) }
                    .width(SliderHandleWidth)
                    .height(handleThickness)
                    .hazeTrackModifier(
                        shape = CircleShape,
                        color = sliderColors.thumbColor,
                        tintAlpha = 0.85f,
                        blurRadius = 16.dp,
                        hazeState = hazeState
                    )
            )
        }

        // Value Indicator anchored to the leading edge of the handle
        val valueIndicatorX = if (isRtl) {
            outerWidthPx / 2f + handleHalfWidthPx + valueIndicatorGapPx
        } else {
            outerWidthPx / 2f - handleHalfWidthPx - valueIndicatorGapPx - valueSlotWidthPx
        }
        val valueIndicatorY = verticalPaddingPx + animatedHandleCenterY - valueSlotHeightPx / 2f

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(valueIndicatorX.roundToInt(), valueIndicatorY.roundToInt()) }
                .width(ValueIndicatorSlotWidth)
                .height(ValueIndicatorSlotHeight),
            contentAlignment = if (isRtl) Alignment.CenterStart else Alignment.CenterEnd
        ) {
            RatingValueIndicator(
                rating = rating,
                visible = !isDismissing && (isInteracting || holdValueIndicator),
                isRtl = isRtl
            )
        }
    }
}

@Composable
private fun RatingValueIndicator(
    rating: Int,
    visible: Boolean,
    isRtl: Boolean
) {
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.75f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "value_indicator_scale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "value_indicator_alpha"
    )

    if (alpha <= 0.01f && !visible) return

    Surface(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
            .graphicsLayer {
                this.scaleX = scale
                this.scaleY = scale
                this.alpha = alpha
                transformOrigin = TransformOrigin(if (isRtl) 0f else 1f, 0.5f)
            },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rating.toString(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = GoogleSansFlexRound,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            )
        }
    }
}

@Composable
private fun Modifier.hazeTrackModifier(
    shape: androidx.compose.ui.graphics.Shape,
    color: Color,
    tintAlpha: Float,
    blurRadius: Dp,
    hazeState: HazeState?
): Modifier {
    val isHazeActive = hazeState != null && HazeBlurController.isHazeEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    return if (isHazeActive && hazeState != null) {
        val hazeStyle = remember(color, tintAlpha, blurRadius) {
            HazeStyle(
                tint = HazeTint(color.copy(alpha = tintAlpha)),
                blurRadius = blurRadius,
                noiseFactor = HazeDefaults.noiseFactor
            )
        }
        this
            .clip(shape)
            .hazeEffect(state = hazeState, style = hazeStyle) {
                forceInvalidateOnPreDraw = true
            }
    } else {
        this
            .clip(shape)
            .background(color)
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
