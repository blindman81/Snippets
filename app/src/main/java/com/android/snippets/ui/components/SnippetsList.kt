package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.snippets.logic.SnippetManager
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.theme.getSnippetTextStyle
import com.android.snippets.ui.util.hapticCombinedClickable
import com.ln.android.snippets.R

private val SnippetsContainerShape = RoundedCornerShape(
    topStart = 4.dp,
    topEnd = 4.dp,
    bottomEnd = 16.dp,
    bottomStart = 16.dp
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SnippetsList(
    snippets: List<String>,
    isSelected: Boolean = false,
    showAddSnippetButton: Boolean = false,
    onAddSnippet: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    horizontalPadding: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    val shouldShowAddButton = showAddSnippetButton && snippets.size < SnippetManager.MAX_SNIPPETS_PER_PHOTO
    val widthModifier = if (snippets.isNotEmpty()) {
        Modifier.fillMaxWidth()
    } else {
        Modifier.wrapContentWidth(Alignment.Start)
    }

    Surface(
        modifier = modifier
            .padding(horizontal = horizontalPadding)
            .then(widthModifier)
            .clip(SnippetsContainerShape)
            .hapticCombinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = SnippetsContainerShape,
        color = MaterialTheme.colorScheme.surfaceBright
    ) {
        if (snippets.isEmpty() && !shouldShowAddButton) {
            Box(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_text_snippet_off),
                    contentDescription = "No snippets",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(24.dp)
                )
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.Start),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                snippets.forEach { snippet ->
                    SnippetPill(
                        snippet = snippet,
                        isSelected = isSelected,
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                }
                if (shouldShowAddButton) {
                    AddSnippetOutlinedButton(
                        enabled = !isSelected,
                        onClick = onAddSnippet
                    )
                }
            }
        }
    }
}

@Composable
private fun AddSnippetOutlinedButton(
    enabled: Boolean,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 4)
    val buttonTextStyle = MaterialTheme.typography.labelLarge.copy(
        fontFamily = LocalAppFontFamily.current,
        fontWeight = FontWeight.SemiBold
    )
    // Match SnippetPill height (text height + 4.dp top/bottom padding) so the container never grows taller.
    val buttonHeight = remember(buttonTextStyle, density) {
        with(density) { textMeasurer.measure("Snippet", buttonTextStyle).size.height.toDp() } + 8.dp
    }

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        OutlinedButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            },
            enabled = enabled,
            shapes = ButtonDefaults.shapesFor(ButtonDefaults.ExtraSmallContainerHeight),
            border = ButtonDefaults.outlinedButtonBorder(enabled = enabled),
            contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 0.dp, bottom = 0.dp),
            modifier = Modifier.height(buttonHeight)
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add",
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(ButtonDefaults.ExtraSmallIconSpacing))
            Text(
                text = "Snippet",
                style = buttonTextStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SnippetPill(
    snippet: String,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    defaultTextColor: Color = MaterialTheme.colorScheme.onSurface,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
) {
    val textColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else defaultTextColor,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "snippetPillTextColor"
    )

    Surface(
        shape = CircleShape,
        color = containerColor,
        border = null,
        modifier = modifier
            .wrapContentWidth()
            .clip(CircleShape)
            .hapticCombinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier.padding(contentPadding),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = snippet,
                style = getSnippetTextStyle(
                    textStyle.copy(
                        fontFamily = LocalAppFontFamily.current,
                        fontWeight = FontWeight.SemiBold
                    )
                ),
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}
