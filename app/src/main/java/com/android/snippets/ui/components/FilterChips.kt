package com.android.snippets.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.EmptyFilterState
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.theme.getSnippetTextStyle
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.SnippetSortType
import com.android.snippets.viewmodel.SnippetsUiState
import com.android.snippets.viewmodel.SnippetsViewModel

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
        showDisplay = true,
        showSort = false,
        lazyListState = lazyListState,
        selectedTabIndex = 0,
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
 * Connected Material 3 toggle button group for choosing how snippets are sorted.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SnippetsSortButtonGroup(
    currentSortType: SnippetSortType,
    onSelectSortType: (SnippetSortType) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    val contentPadding = FilledTonalToggleButtonDefaults.contentPaddingFor(
        buttonSize = FilledTonalToggleButtonDefaults.size,
        hasStartIcon = false
    )
    val compressionLimit = contentPadding.calculateEndPadding(layoutDirection)
    val sortIcon = if (currentSortType == SnippetSortType.Old) {
        Icons.Rounded.ArrowDownward
    } else {
        Icons.Rounded.ArrowUpward
    }

    val sortItems = listOf(
        m3ButtonItem(
            icon = sortIcon,
            contentDescription = if (currentSortType == SnippetSortType.Old) "Oldest Snippets" else "Newest Snippets",
            tooltip = if (currentSortType == SnippetSortType.Old) "Oldest Snippets" else "Newest Snippets",
            isSelected = currentSortType == SnippetSortType.New || currentSortType == SnippetSortType.Old,
            iconSize = FilledTonalToggleButtonDefaults.IconSize,
            onClick = {
                if (currentSortType == SnippetSortType.New) {
                    onSelectSortType(SnippetSortType.Old)
                } else {
                    onSelectSortType(SnippetSortType.New)
                }
            }
        ),
        m3ButtonItem(
            icon = if (currentSortType == SnippetSortType.Emoji) Icons.Filled.Mood else Icons.Rounded.Mood,
            contentDescription = "Emojis",
            tooltip = "Emoji",
            isSelected = currentSortType == SnippetSortType.Emoji,
            iconSize = FilledTonalToggleButtonDefaults.IconSize,
            onClick = {
                onSelectSortType(SnippetSortType.Emoji)
            }
        ),
        m3ButtonItem(
            icon = Icons.Rounded.SortByAlpha,
            contentDescription = "Sort A-Z",
            tooltip = "A-Z",
            isSelected = currentSortType == SnippetSortType.AZ,
            iconSize = FilledTonalToggleButtonDefaults.IconSize,
            onClick = {
                onSelectSortType(SnippetSortType.AZ)
            }
        )
    )

    ButtonGroup(
        overflowIndicator = { menuState ->
            ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
        },
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically
    ) {
        sortItems.forEachIndexed { index, item ->
            customItem(
                buttonGroupContent = {
                    val interactionSource = remember { MutableInteractionSource() }
                    val isSelected = item.isSelected == true
                    val shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        sortItems.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    }

                    ActionTooltipBox(
                        tooltip = item.tooltip,
                        modifier = Modifier.animateWidth(
                            interactionSource = interactionSource,
                            compressionLimit = compressionLimit
                        ),
                        fillContentWidth = true
                    ) { buttonModifier ->
                        FilledTonalToggleButton(
                            checked = isSelected,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                item.onClick?.invoke()
                            },
                            shapes = shapes,
                            contentPadding = contentPadding,
                            interactionSource = interactionSource,
                            modifier = buttonModifier.semantics {
                                role = Role.RadioButton
                                item.contentDescription?.let { contentDescription = it }
                            }
                        ) {
                            item.icon(Modifier, LocalContentColor.current)
                        }
                    }
                },
                menuContent = { state ->
                    DropdownMenuItem(
                        text = { Text(item.tooltip ?: item.contentDescription ?: "") },
                        onClick = {
                            state.dismiss()
                            item.onClick?.invoke()
                        }
                    )
                }
            )
        }
    }
}

/**
 * Displays a scrollable [FlowRow] of Material 3 [FilterChip]s for secondary search tabs
 * (Ratings, Location, and Names), or [EmptyFilterState] when [items] is empty.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoFilterChips(
    items: List<String>,
    listState: LazyListState,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    leadingIcon: (@Composable (String) -> Unit)? = null,
    showLabelText: Boolean = true,
    onChipClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val chipTextStyle = getSnippetTextStyle(
        MaterialTheme.typography.bodyMedium.copy(
            fontFamily = LocalAppFontFamily.current,
            fontWeight = FontWeight.SemiBold
        )
    )
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(listState)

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
                        FilterChip(
                            selected = false,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onChipClick(item)
                            },
                            label = {
                                if (showLabelText) {
                                    Text(
                                        text = item,
                                        style = chipTextStyle,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                } else {
                                    leadingIcon?.invoke(item)
                                }
                            },
                            shapes = FilterChipDefaults.shapes(shape = RoundedCornerShape(12.dp)),
                            leadingIcon = if (showLabelText) leadingIcon?.let { icon -> { icon(item) } } else null
                        )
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
