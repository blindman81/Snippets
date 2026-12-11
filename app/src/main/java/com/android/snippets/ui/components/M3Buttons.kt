package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.annotation.DrawableRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/**
 * Item specification for M3 connected button groups and action menus.
 */
data class M3ButtonItem(
    val icon: @Composable (modifier: Modifier, tint: Color) -> Unit,
    val contentDescription: String? = null,
    val tooltip: String? = null,
    val enabled: Boolean = true,
    val isSelected: Boolean? = null,
    val modifier: Modifier = Modifier,
    val onClick: (() -> Unit)? = null,
    val badge: (@Composable BoxScope.() -> Unit)? = null
)

fun m3ButtonItem(
    icon: ImageVector,
    contentDescription: String? = null,
    tooltip: String? = null,
    enabled: Boolean = true,
    isSelected: Boolean? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    iconSize: Dp = 24.dp,
    badge: (@Composable BoxScope.() -> Unit)? = null
): M3ButtonItem {
    return M3ButtonItem(
        icon = { iconModifier, tint ->
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = iconModifier.size(iconSize),
                tint = tint
            )
        },
        contentDescription = contentDescription,
        tooltip = tooltip,
        enabled = enabled,
        isSelected = isSelected,
        modifier = modifier,
        onClick = onClick,
        badge = badge
    )
}

fun m3ButtonItem(
    @DrawableRes icon: Int,
    contentDescription: String? = null,
    tooltip: String? = null,
    enabled: Boolean = true,
    isSelected: Boolean? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    iconSize: Dp = 24.dp,
    badge: (@Composable BoxScope.() -> Unit)? = null
): M3ButtonItem {
    return M3ButtonItem(
        icon = { iconModifier, tint ->
            Icon(
                painter = painterResource(id = icon),
                contentDescription = contentDescription,
                modifier = iconModifier.size(iconSize),
                tint = tint
            )
        },
        contentDescription = contentDescription,
        tooltip = tooltip,
        enabled = enabled,
        isSelected = isSelected,
        modifier = modifier,
        onClick = onClick,
        badge = badge
    )
}

fun m3ButtonItem(
    contentDescription: String? = null,
    tooltip: String? = null,
    enabled: Boolean = true,
    isSelected: Boolean? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    badge: (@Composable BoxScope.() -> Unit)? = null,
    icon: @Composable (modifier: Modifier, tint: Color) -> Unit
): M3ButtonItem {
    return M3ButtonItem(
        icon = icon,
        contentDescription = contentDescription,
        tooltip = tooltip,
        enabled = enabled,
        isSelected = isSelected,
        modifier = modifier,
        onClick = onClick,
        badge = badge
    )
}

/**
 * Material 3 Expressive wide pill icon button using the default M3 small wide container spec
 * (`IconButtonDefaults.smallContainerSize(IconButtonWidthOption.Wide)` and
 * `IconButtonDefaults.shapes()`), with tonal colors (`secondaryContainer` / `onSecondaryContainer`)
 * at rest and transitioning to `primary` when selected, touched, or tapped.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun M3IconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tooltip: String? = null,
    isSelected: Boolean = false,
    enabled: Boolean = true,
    containerSize: DpSize = IconButtonDefaults.smallContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide),
    iconSize: Dp = IconButtonDefaults.smallIconSize,
    shapes: IconButtonShapes = IconButtonDefaults.shapes(),
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    hapticFeedback: HapticFeedbackType? = HapticFeedbackType.ContextClick,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() }
) {
    M3IconButton(
        onClick = onClick,
        modifier = modifier,
        tooltip = tooltip,
        isSelected = isSelected,
        enabled = enabled,
        containerSize = containerSize,
        shapes = shapes,
        containerColor = containerColor,
        contentColor = contentColor,
        selectedContainerColor = selectedContainerColor,
        selectedContentColor = selectedContentColor,
        hapticFeedback = hapticFeedback,
        interactionSource = interactionSource
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun M3IconButton(
    onClick: () -> Unit,
    @DrawableRes icon: Int,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tooltip: String? = null,
    isSelected: Boolean = false,
    enabled: Boolean = true,
    containerSize: DpSize = IconButtonDefaults.smallContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide),
    iconSize: Dp = IconButtonDefaults.smallIconSize,
    shapes: IconButtonShapes = IconButtonDefaults.shapes(),
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    hapticFeedback: HapticFeedbackType? = HapticFeedbackType.ContextClick,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() }
) {
    M3IconButton(
        onClick = onClick,
        modifier = modifier,
        tooltip = tooltip,
        isSelected = isSelected,
        enabled = enabled,
        containerSize = containerSize,
        shapes = shapes,
        containerColor = containerColor,
        contentColor = contentColor,
        selectedContainerColor = selectedContainerColor,
        selectedContentColor = selectedContentColor,
        hapticFeedback = hapticFeedback,
        interactionSource = interactionSource
    ) {
        Icon(
            painter = painterResource(id = icon),
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun M3IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tooltip: String? = null,
    isSelected: Boolean = false,
    enabled: Boolean = true,
    containerSize: DpSize = IconButtonDefaults.smallContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide),
    shapes: IconButtonShapes = IconButtonDefaults.shapes(),
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    hapticFeedback: HapticFeedbackType? = HapticFeedbackType.ContextClick,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    ActionTooltipBox(tooltip = tooltip) { _ ->
        TonalIconButton(
            onClick = {
                hapticFeedback?.let { haptic.performHapticFeedback(it) }
                onClick()
            },
            modifier = modifier.size(containerSize),
            enabled = enabled,
            isSelected = isSelected,
            shapes = shapes,
            containerColor = containerColor,
            contentColor = contentColor,
            selectedContainerColor = selectedContainerColor,
            selectedContentColor = selectedContentColor,
            interactionSource = interactionSource,
            content = content
        )
    }
}

/**
 * Wraps [content] in a Material 3 [TooltipBox] with a centered [PlainTooltip] when [tooltip] is non-null.
 *
 * When [fillContentWidth] is true, wraps [TooltipBox] in a `Box(modifier = modifier, propagateMinConstraints = true)`
 * because `TooltipBox` internally nests `WrappedAnchor` inside an un-modified `Box`, which would
 * otherwise hide `ParentDataModifierNode` modifiers (`ButtonGroupScope.animateWidth` and `weight`)
 * from a parent `ButtonGroup`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActionTooltipBox(
    tooltip: String?,
    modifier: Modifier = Modifier,
    fillContentWidth: Boolean = false,
    content: @Composable (Modifier) -> Unit
) {
    if (tooltip != null) {
        val tooltipContent: @Composable (Modifier) -> Unit = { tooltipModifier ->
            TooltipBox(
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                tooltip = {
                    PlainTooltip(
                        containerColor = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Box(
                            modifier = Modifier.defaultMinSize(minWidth = 24.dp, minHeight = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tooltip,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                },
                state = rememberTooltipState(),
                modifier = tooltipModifier
            ) {
                content(if (fillContentWidth) Modifier.fillMaxWidth() else Modifier)
            }
        }
        if (fillContentWidth) {
            Box(
                modifier = modifier,
                propagateMinConstraints = true
            ) {
                tooltipContent(Modifier.fillMaxWidth())
            }
        } else {
            tooltipContent(modifier)
        }
    } else {
        content(modifier)
    }
}
