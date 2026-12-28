@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
 * Material 3 Expressive Segmented List Item using standard M3 colors, shapes, padding, and slots.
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
    selected: Boolean = false,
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

    val hasSubtext = !subtext.isNullOrBlank()

    val leadingContentComposable: (@Composable () -> Unit)? = leadingContent ?: if (icon != null) {
        {
            val iconClickModifier = if (enabled && (consumeIconClick || onIconClick != null)) {
                Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onIconClick?.invoke() }
                )
            } else {
                Modifier
            }

            Box(
                modifier = iconClickModifier,
                contentAlignment = Alignment.Center
            ) {
                when (icon) {
                    is ImageVector -> Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    is Int -> Icon(
                        painter = painterResource(id = icon),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    is String -> Text(
                        text = icon,
                        style = (if (icon.length > 3) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium).copy(
                            fontFamily = LocalAppFontFamily.current
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    is Number -> Text(
                        text = icon.toString(),
                        style = (if (icon.toString().length > 3) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium).copy(
                            fontFamily = LocalAppFontFamily.current
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    } else null

    val textContentComposable: @Composable () -> Unit = {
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
    }

    val supportingContentComposable: (@Composable () -> Unit)? = if (hasSubtext) {
        {
            val baseSubtextStyle = MaterialTheme.typography.bodyMedium
            Text(
                text = subtext.orEmpty(),
                style = baseSubtextStyle.copy(
                    fontFamily = LocalAppFontFamily.current,
                    fontWeight = subtextFontWeight ?: baseSubtextStyle.fontWeight
                ),
                maxLines = subtextMaxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else null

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
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        interactionSource = interactionSource,
        modifier = modifier.fillMaxWidth(),
        leadingContent = leadingContentComposable,
        trailingContent = trailingContent,
        supportingContent = supportingContentComposable,
        content = textContentComposable,
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer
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
