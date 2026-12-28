@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.theme.LocalAppFontFamily

/**
 * Material 3 Expressive Segmented List Item.
 * Features a circular surface container for leading icons and smoothly morphs all corners to 16dp when tapped or held.
 * Default containerColor is surfaceContainer.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveSegmentedListItem(
    index: Int,
    count: Int,
    label: String,
    icon: Any? = null, // ImageVector, Int (@DrawableRes), String/Number, or null for text-only item
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    subtext: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    iconContainerColor: Color = MaterialTheme.colorScheme.surface,
    iconColor: Color = MaterialTheme.colorScheme.onSurface,
    iconShape: Shape = CircleShape,
    selected: Boolean = false,
    selectedContainerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    selectedContentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    consumeIconClick: Boolean = false,
    onIconClick: (() -> Unit)? = null,
    labelMaxLines: Int = 1,
    subtextMaxLines: Int = 2,
    labelFontWeight: FontWeight? = null,
    subtextFontWeight: FontWeight? = null,
    labelContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    // Segmented list corner shapes: 16dp rounded corners for lists with stable state across recompositions
    val itemShapes = remember(index, count) {
        val baseTopStart = if (index == 0 || count == 1) 16.dp else 4.dp
        val baseTopEnd = if (index == 0 || count == 1) 16.dp else 4.dp
        val baseBottomStart = if (index == count - 1 || count == 1) 16.dp else 4.dp
        val baseBottomEnd = if (index == count - 1 || count == 1) 16.dp else 4.dp

        val baseShape = RoundedCornerShape(
            topStart = baseTopStart,
            topEnd = baseTopEnd,
            bottomEnd = baseBottomEnd,
            bottomStart = baseBottomStart
        )
        val pressedShape = RoundedCornerShape(16.dp)

        ListItemShapes(
            shape = baseShape,
            selectedShape = pressedShape,
            pressedShape = pressedShape,
            focusedShape = pressedShape,
            hoveredShape = pressedShape,
            draggedShape = pressedShape
        )
    }

    val hasLeading = leadingContent != null || icon != null
    val hasSubtext = !subtext.isNullOrBlank()
    // Adjusted padding: 12dp start padding when icon/leading is present, 16dp when null
    val startPadding = if (hasLeading) 12.dp else 16.dp
    val contentPadding = remember(startPadding, hasSubtext) {
        if (!hasSubtext) {
            PaddingValues(start = startPadding, end = 16.dp, top = 10.dp, bottom = 10.dp)
        } else {
            PaddingValues(start = startPadding, end = 16.dp, top = 12.dp, bottom = 12.dp)
        }
    }

    val leadingContentComposable: (@Composable () -> Unit)? = leadingContent ?: if (icon != null) {
        {
            val animatedIconContainerColor by animateColorAsState(
                targetValue = iconContainerColor,
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "segmented_list_icon_container_color"
            )
            val animatedIconColor by animateColorAsState(
                targetValue = if (enabled) iconColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "segmented_list_icon_color"
            )
            val iconClickModifier = if (enabled && (consumeIconClick || onIconClick != null)) {
                Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onIconClick?.invoke() }
                )
            } else {
                Modifier
            }

            Surface(
                shape = iconShape,
                color = animatedIconContainerColor,
                modifier = Modifier
                    .size(44.dp)
                    .then(iconClickModifier)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when (icon) {
                        is ImageVector -> Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = animatedIconColor
                        )
                        is Int -> Icon(
                            painter = painterResource(id = icon),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = animatedIconColor
                        )
                        is String -> Text(
                            text = icon,
                            style = (if (icon.length > 3) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium).copy(
                                fontFamily = LocalAppFontFamily.current
                            ),
                            color = animatedIconColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                        is Number -> Text(
                            text = icon.toString(),
                            style = (if (icon.toString().length > 3) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium).copy(
                                fontFamily = LocalAppFontFamily.current
                            ),
                            color = animatedIconColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    } else null

    val textContentComposable: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.Center) {
            if (labelContent != null) {
                labelContent()
            } else {
                val baseLabelStyle = MaterialTheme.typography.titleMedium
                Text(
                    text = label,
                    style = baseLabelStyle.copy(
                        fontWeight = labelFontWeight ?: baseLabelStyle.fontWeight,
                        fontFamily = LocalAppFontFamily.current
                    ),
                    maxLines = labelMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (hasSubtext) {
                val subtextColor by animateColorAsState(
                    targetValue = when {
                        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        selected -> selectedContentColor.copy(alpha = 0.85f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "segmented_list_subtext_color"
                )
                val baseSubtextStyle = MaterialTheme.typography.bodyMedium
                Text(
                    text = subtext.orEmpty(),
                    style = baseSubtextStyle.copy(
                        fontFamily = LocalAppFontFamily.current,
                        fontWeight = subtextFontWeight ?: baseSubtextStyle.fontWeight
                    ),
                    color = subtextColor,
                    maxLines = subtextMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    val onItemClick: () -> Unit = remember(haptic, onClick, enabled) {
        {
            if (enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick?.invoke()
            }
            Unit
        }
    }

    SegmentedListItem(
        selected = selected,
        onClick = onItemClick,
        onLongClick = onLongClick,
        enabled = enabled,
        shapes = itemShapes,
        interactionSource = interactionSource,
        contentPadding = contentPadding,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (!hasSubtext) 64.dp else 72.dp),
        leadingContent = leadingContentComposable,
        trailingContent = trailingContent,
        content = textContentComposable,
        colors = ListItemDefaults.segmentedColors(
            containerColor = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledContainerColor = containerColor,
            selectedContainerColor = selectedContainerColor,
            selectedContentColor = selectedContentColor,
            selectedSupportingContentColor = selectedContentColor
        )
    )
}

/**
 * Left-aligned section header styled for grouped settings, stats, and segmented lists.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    startPadding: Dp = 8.dp
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(
            fontFamily = LocalAppFontFamily.current
        ),
        color = color,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startPadding)
    )
}
