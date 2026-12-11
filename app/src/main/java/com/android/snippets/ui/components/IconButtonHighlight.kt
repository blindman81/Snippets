package com.android.snippets.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tracks whether a button should appear in its primary highlight state: true whenever [isSelected]
 * is true, while actively pressed/held, or briefly after a quick tap release.
 */
@Composable
fun rememberPrimaryHighlightState(
    interactionSource: MutableInteractionSource,
    isSelected: Boolean = false,
    enabled: Boolean = true,
    tapDurationMillis: Long = 180L
): State<Boolean> {
    var isHeld by remember { mutableStateOf(false) }
    var tapLatched by remember { mutableStateOf(false) }

    LaunchedEffect(interactionSource, enabled, tapDurationMillis) {
        if (!enabled) {
            isHeld = false
            tapLatched = false
            return@LaunchedEffect
        }
        var latchJob: Job? = null
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    latchJob?.cancel()
                    tapLatched = false
                    isHeld = true
                }
                is PressInteraction.Release -> {
                    isHeld = false
                    latchJob?.cancel()
                    tapLatched = true
                    latchJob = launch {
                        delay(tapDurationMillis)
                        tapLatched = false
                    }
                }
                is PressInteraction.Cancel -> {
                    isHeld = false
                    latchJob?.cancel()
                    tapLatched = false
                }
            }
        }
    }

    return remember(isSelected, enabled) {
        derivedStateOf { enabled && (isSelected || isHeld || tapLatched) }
    }
}

/**
 * Animates container and content colors between [containerColor]/[contentColor] and
 * [selectedContainerColor]/[selectedContentColor] using M3 Expressive fastEffectsSpec.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberM3ButtonColors(
    isPrimary: Boolean,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary
): Pair<Color, Color> {
    val animatedContainer by animateColorAsState(
        targetValue = if (isPrimary) selectedContainerColor else containerColor,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "m3_button_container_color"
    )
    val animatedContent by animateColorAsState(
        targetValue = if (isPrimary) selectedContentColor else contentColor,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "m3_button_content_color"
    )
    return animatedContainer to animatedContent
}

/**
 * Default [FilledTonalIconButton] with primary highlight behavior on selection, press/hold, and
 * brief tap release.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isSelected: Boolean = false,
    shapes: IconButtonShapes = IconButtonDefaults.shapes(),
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit
) {
    val isPrimary by rememberPrimaryHighlightState(
        interactionSource = interactionSource,
        isSelected = isSelected,
        enabled = enabled
    )
    val (animatedContainerColor, animatedContentColor) = rememberM3ButtonColors(
        isPrimary = isPrimary,
        containerColor = containerColor,
        contentColor = contentColor,
        selectedContainerColor = selectedContainerColor,
        selectedContentColor = selectedContentColor
    )
    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shapes = shapes,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = animatedContainerColor,
            contentColor = animatedContentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.38f),
            disabledContentColor = contentColor.copy(alpha = 0.38f)
        ),
        interactionSource = interactionSource,
        content = content
    )
}

/**
 * Returns animated [ToggleButtonColors] for a tonal toggle button that uses tonal colors at rest
 * and transitions to [selectedContainerColor]/[selectedContentColor] when selected, pressed/held,
 * or briefly after a quick tap release.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberTonalToggleButtonHighlightColors(
    interactionSource: MutableInteractionSource,
    isSelected: Boolean,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary
): ToggleButtonColors {
    val isPrimary by rememberPrimaryHighlightState(
        interactionSource = interactionSource,
        isSelected = isSelected,
        enabled = enabled
    )
    val (animatedContainerColor, animatedContentColor) = rememberM3ButtonColors(
        isPrimary = isPrimary,
        containerColor = containerColor,
        contentColor = contentColor,
        selectedContainerColor = selectedContainerColor,
        selectedContentColor = selectedContentColor
    )
    return FilledTonalToggleButtonDefaults.colors(
        containerColor = animatedContainerColor,
        contentColor = animatedContentColor,
        disabledContainerColor = containerColor.copy(alpha = 0.38f),
        disabledContentColor = contentColor.copy(alpha = 0.38f),
        checkedContainerColor = animatedContainerColor,
        checkedContentColor = animatedContentColor
    )
}

/**
 * Returns animated [ButtonColors] for a tonal button that uses tonal colors at rest and
 * transitions to [selectedContainerColor]/[selectedContentColor] when selected, pressed/held, or
 * briefly after a quick tap release.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberTonalButtonHighlightColors(
    interactionSource: MutableInteractionSource,
    isSelected: Boolean = false,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary
): ButtonColors {
    val isPrimary by rememberPrimaryHighlightState(
        interactionSource = interactionSource,
        isSelected = isSelected,
        enabled = enabled
    )
    val (animatedContainerColor, animatedContentColor) = rememberM3ButtonColors(
        isPrimary = isPrimary,
        containerColor = containerColor,
        contentColor = contentColor,
        selectedContainerColor = selectedContainerColor,
        selectedContentColor = selectedContentColor
    )
    return ButtonDefaults.filledTonalButtonColors(
        containerColor = animatedContainerColor,
        contentColor = animatedContentColor,
        disabledContainerColor = containerColor.copy(alpha = 0.38f),
        disabledContentColor = contentColor.copy(alpha = 0.38f)
    )
}
