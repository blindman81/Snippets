package com.android.snippets.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.EmptyFilterState
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.theme.getSnippetTextStyle
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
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
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoFilterChips(
    items: List<String>,
    listState: LazyListState,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    leadingIcon: (@Composable (String) -> Unit)? = null,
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
                                Text(
                                    text = item,
                                    style = chipTextStyle,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            shapes = FilterChipDefaults.shapes(shape = RoundedCornerShape(12.dp)),
                            leadingIcon = leadingIcon?.let { icon -> { icon(item) } }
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
