package com.android.snippets.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.snippets.logic.SnippetManager
import com.android.snippets.ui.theme.GoogleSansFlexRound
import com.android.snippets.ui.theme.getSnippetTextStyle
import com.android.snippets.ui.theme.rememberSnippetBackgroundColor
import com.android.snippets.ui.theme.rememberSnippetTextColor
import com.ln.android.snippets.R

private data class SnippetContainerRows(
    val firstRow: List<String>,
    val secondRow: List<String>,
    val addInFirstRow: Boolean,
    val addInSecondRow: Boolean
)

@Composable
fun SnippetContainerList(
    snippets: List<String>,
    isSelected: Boolean = false,
    showAddSnippetButton: Boolean = false,
    onAddSnippet: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val containerWidthPx = LocalWindowInfo.current.containerSize.width
    val textMeasurer = rememberTextMeasurer(cacheSize = 64)
    val textStyle = getSnippetTextStyle(
        MaterialTheme.typography.labelLarge.copy(
            fontFamily = GoogleSansFlexRound,
            fontWeight = FontWeight.SemiBold
        )
    )
    val buttonTextStyle = MaterialTheme.typography.labelLarge.copy(
        fontFamily = GoogleSansFlexRound,
        fontWeight = FontWeight.SemiBold
    )

    val cardMaxWidth = if (containerWidthPx > 0) {
        with(density) { containerWidthPx.toDp() }
    } else {
        400.dp
    }
    // Card padding is 16.dp start + 16.dp end = 32.dp
    // Container inner padding is 10.dp start + 10.dp end = 20.dp
    val maxInnerWidth = (cardMaxWidth - 32.dp - 20.dp).coerceAtLeast(0.dp)
    val chipSpacing = 6.dp
    val shouldShowAddButton = showAddSnippetButton && snippets.size < SnippetManager.MAX_SNIPPETS_PER_PHOTO

    val rows = remember(snippets, shouldShowAddButton, maxInnerWidth, textStyle, buttonTextStyle, density) {
        val row1 = mutableListOf<String>()
        val row2 = mutableListOf<String>()
        var currentWidth = 0.dp

        for (i in snippets.indices) {
            val snippet = snippets[i]
            val textWidthPx = textMeasurer.measure(snippet, textStyle).size.width
            val textWidthDp = with(density) { textWidthPx.toDp() }
            // Snippet pill has 8.dp horizontal padding on start and end = 16.dp
            val chipWidth = textWidthDp + 16.dp

            val neededWidth = if (row1.isEmpty()) chipWidth else chipSpacing + chipWidth

            if (row2.isEmpty() && (row1.isEmpty() || currentWidth + neededWidth <= maxInnerWidth)) {
                row1.add(snippet)
                currentWidth += neededWidth
            } else {
                row2.add(snippet)
            }
        }

        var addInFirstRow = false
        var addInSecondRow = false
        if (shouldShowAddButton) {
            if (row1.isEmpty()) {
                addInFirstRow = true
            } else if (row2.isEmpty()) {
                val buttonTextWidthDp = with(density) {
                    textMeasurer.measure("Snippet", buttonTextStyle).size.width.toDp()
                }
                val addButtonWidth = (
                    buttonTextWidthDp + 18.dp + ButtonDefaults.ExtraSmallIconSpacing + 22.dp
                ).coerceAtLeast(ButtonDefaults.MinWidth)
                if (currentWidth + chipSpacing + addButtonWidth <= maxInnerWidth) {
                    addInFirstRow = true
                } else {
                    addInSecondRow = true
                }
            } else {
                addInSecondRow = true
            }
        }

        SnippetContainerRows(
            firstRow = row1,
            secondRow = row2,
            addInFirstRow = addInFirstRow,
            addInSecondRow = addInSecondRow
        )
    }

    val hasSecondContainer = rows.secondRow.isNotEmpty() || rows.addInSecondRow
    val firstContainerShape = if (hasSecondContainer) {
        RoundedCornerShape(4.dp)
    } else {
        RoundedCornerShape(
            topStart = 4.dp,
            topEnd = 4.dp,
            bottomEnd = 16.dp,
            bottomStart = 16.dp
        )
    }
    val secondContainerShape = RoundedCornerShape(
        topStart = 4.dp,
        topEnd = 4.dp,
        bottomEnd = 16.dp,
        bottomStart = 16.dp
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        SegmentedSnippetContainer(
            snippets = rows.firstRow,
            shape = firstContainerShape,
            isSelected = isSelected,
            showAddSnippetButton = rows.addInFirstRow,
            onAddSnippet = onAddSnippet,
            onClick = onClick,
            onLongClick = onLongClick,
            fillFullWidth = rows.firstRow.isNotEmpty()
        )

        if (hasSecondContainer) {
            SegmentedSnippetContainer(
                snippets = rows.secondRow,
                shape = secondContainerShape,
                isSelected = isSelected,
                showAddSnippetButton = rows.addInSecondRow,
                onAddSnippet = onAddSnippet,
                onClick = onClick,
                onLongClick = onLongClick,
                fillFullWidth = true
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SegmentedSnippetContainer(
    snippets: List<String>,
    shape: Shape,
    isSelected: Boolean = false,
    showAddSnippetButton: Boolean = false,
    onAddSnippet: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    fillFullWidth: Boolean = false
) {
    val view = LocalView.current
    val containerInteractionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .padding(start = 16.dp, end = 16.dp)
            .then(
                if (fillFullWidth) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier.wrapContentWidth(Alignment.Start)
                }
            )
            .combinedClickable(
                interactionSource = containerInteractionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onClick()
                },
                onLongClick = {
                    onLongClick?.let {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        it.invoke()
                    }
                }
            ),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceBright
    ) {
        if (snippets.isEmpty() && !showAddSnippetButton) {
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
                if (showAddSnippetButton) {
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
    val view = LocalView.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 4)
    val buttonTextStyle = MaterialTheme.typography.labelLarge.copy(
        fontFamily = GoogleSansFlexRound,
        fontWeight = FontWeight.SemiBold
    )
    // Match SnippetPill height (text height + 4.dp top/bottom padding) so the container never grows taller.
    val buttonHeight = remember(buttonTextStyle, density) {
        with(density) { textMeasurer.measure("Snippet", buttonTextStyle).size.height.toDp() } + 8.dp
    }

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        OutlinedButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SnippetPill(
    snippet: String,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val view = LocalView.current
    val snippetColor = rememberSnippetBackgroundColor()
    val snippetInteractionSource = remember { MutableInteractionSource() }

    Surface(
        shape = CircleShape,
        color = if (isSelected) MaterialTheme.colorScheme.surfaceContainer else snippetColor,
        border = null,
        modifier = Modifier
            .wrapContentWidth()
            .clip(CircleShape)
            .combinedClickable(
                interactionSource = snippetInteractionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onClick()
                },
                onLongClick = {
                    onLongClick?.let {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        it.invoke()
                    }
                }
            )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = snippet,
                style = getSnippetTextStyle(
                    MaterialTheme.typography.labelLarge.copy(
                        fontFamily = GoogleSansFlexRound,
                        fontWeight = FontWeight.SemiBold
                    )
                ),
                color = if (isSelected) MaterialTheme.colorScheme.primary else rememberSnippetTextColor(),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}
