@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.android.snippets.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.EmptyFilterState
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.theme.getSnippetTextStyle
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.SnippetsUiState
import com.android.snippets.viewmodel.SnippetsViewModel
import com.ln.android.snippets.R

/**
 * Displays the snippets sort button group above [FilterSnippetContent].
 */
@Composable
fun SnippetsChips(
    viewModel: SnippetsViewModel,
    uiState: SnippetsUiState,
    lazyListState: LazyListState,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    onSnippetClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    FilterSnippetContent(
        viewModel = viewModel,
        uiState = uiState,
        lazyListState = lazyListState,
        topPadding = topPadding,
        bottomPadding = bottomPadding,
        onSnippetClick = onSnippetClick,
        topHeader = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                SnippetsSortButtonGroup(
                    currentSortType = uiState.snippetSortType,
                    onSelectSortType = { sortType ->
                        viewModel.snippetSortType = sortType
                    }
                )
            }
        },
        modifier = modifier.fillMaxSize()
    )
}

/**
 * Displays a scrollable [FlowRow] of Material 3 [FilterChip]s for secondary search tabs
 * (Ratings, Location, and Names), or [EmptyFilterState] when [items] is empty.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PhotoFilterChips(
    items: List<String>,
    listState: LazyListState,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    leadingIcon: (@Composable (String) -> Unit)? = null,
    onChipClick: (String) -> Unit,
    onChipDelete: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val chipTextStyle = getSnippetTextStyle(
        MaterialTheme.typography.bodyMedium.copy(
            fontFamily = LocalAppFontFamily.current
        )
    )
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(listState)
    val chipShape = RoundedCornerShape(12.dp)

    if (items.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(top = topPadding, bottom = bottomPadding),
            contentAlignment = Alignment.Center
        ) {
            EmptyFilterState()
        }
        return
    }

    LazyColumn(
        state = listState,
        overscrollEffect = overscrollEffect,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topPadding + 8.dp, bottom = 8.dp)
    ) {
        item(key = "filter_chips_flow") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items.forEach { item ->
                    key(item) {
                        if (onChipDelete == null) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onChipClick(item)
                                },
                                label = {
                                    Text(
                                        text = item,
                                        style = chipTextStyle,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                shapes = FilterChipDefaults.shapes(shape = chipShape),
                                leadingIcon = leadingIcon?.let { icon -> { icon(item) } }
                            )
                        } else {
                            FilterChipWithDeleteMenu(
                                label = item,
                                textStyle = chipTextStyle,
                                selected = false,
                                leadingIcon = leadingIcon?.let { icon -> { icon(item) } },
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onChipClick(item)
                                },
                                onDelete = { onChipDelete(item) }
                            )
                        }
                    }
                }
            }
        }
        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.navigationBarsPadding())
            Spacer(modifier = Modifier.height(16.dp + bottomPadding))
        }
    }
}

/**
 * Filter-chip-styled button that supports both tap and long-press to open a Material 3 Expressive
 * delete menu anchored directly below the chip.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FilterChipWithDeleteMenu(
    label: String,
    textStyle: TextStyle,
    selected: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val chipShape = RoundedCornerShape(12.dp)
    var menuExpanded by remember { mutableStateOf(false) }
    val minTouchSize = LocalMinimumInteractiveComponentSize.current
    val verticalTouchPadding = ((minTouchSize - FilterChipDefaults.Height) / 2)
        .coerceAtLeast(0.dp)
    val popupPositionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
        dropdownMenuAnchorPosition = MenuAnchorPosition.Below,
        offset = DpOffset(0.dp, 2.dp - verticalTouchPadding)
    )
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        Color.Transparent
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val iconColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.primary
    }

    Box(
        modifier = modifier.minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .clip(chipShape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuExpanded = true
                    },
                    onLongClickLabel = "Delete $label"
                ),
            shape = chipShape,
            color = containerColor,
            contentColor = contentColor,
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected
            )
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = FilterChipDefaults.Height)
                    .padding(
                        start = if (leadingIcon != null) 8.dp else 16.dp,
                        end = 16.dp
                    ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingIcon != null) {
                    CompositionLocalProvider(LocalContentColor provides iconColor) {
                        leadingIcon()
                    }
                }
                Text(
                    text = label,
                    style = textStyle,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        DropdownMenuPopup(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            popupPositionProvider = popupPositionProvider
        ) {
            DropdownMenuGroup(
                shapes = MenuDefaults.groupShape(0, 1)
            ) {
                DropdownMenuItem(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        menuExpanded = false
                        onDelete()
                    },
                    text = {
                        Text(
                            text = "Delete",
                            fontFamily = LocalAppFontFamily.current
                        )
                    },
                    shape = MenuDefaults.itemShape(0, 1).shape,
                    leadingIcon = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_delete_outlined),
                            contentDescription = null,
                            modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                        )
                    }
                )
            }
        }
    }
}
