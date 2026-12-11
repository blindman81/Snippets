package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import com.android.snippets.ui.EmptyFilterState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.android.snippets.logic.PhotoSearchHelper
import com.android.snippets.viewmodel.SnippetsUiState
import com.android.snippets.viewmodel.SnippetsViewModel
import com.android.snippets.viewmodel.SnippetSortType
import com.android.snippets.ui.theme.getSnippetTextStyle
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect

private sealed interface SnippetListEntry {
    val key: String

    data class Header(
        override val key: String,
        val title: String,
        val isFirst: Boolean
    ) : SnippetListEntry

    data class ChipRow(
        override val key: String,
        val snippets: List<String>,
        val bottomPadding: Dp
    ) : SnippetListEntry
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterSnippetContent(   
    viewModel: SnippetsViewModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showDisplay: Boolean = false,
    showSort: Boolean = true,
    lazyListState: LazyListState? = null,
    selectedTabIndex: Int = 0,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    topHeader: (@Composable () -> Unit)? = null,
    onSnippetClick: ((String) -> Unit)? = null,
    uiState: SnippetsUiState = viewModel.uiState.collectAsStateWithLifecycle().value
) {
    val haptic = LocalHapticFeedback.current
    val internalListState = rememberLazyListState()
    val effectiveListState = lazyListState ?: internalListState
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(effectiveListState)
    var previousSortType by remember { mutableStateOf(uiState.snippetSortType) }

    LaunchedEffect(uiState.snippetSortType) {
        if (previousSortType != uiState.snippetSortType) {
            previousSortType = uiState.snippetSortType
            effectiveListState.scrollToItem(0)
        }
    }

    val photosInTab = remember(uiState.photos, uiState.filteringCategory, uiState.boxIcons) {
        val cat = uiState.filteringCategory ?: "Box"
        PhotoSearchHelper.filterPhotosByTab(uiState.photos, cat, uiState.boxIcons)
    }

    val allSnippets = remember(photosInTab) {
        val set = LinkedHashSet<String>()
        for (photo in photosInTab) {
            set.addAll(photo.snippets)
        }
        set.toList()
    }

    val snippetCreationDates = remember(uiState.photos, uiState.snippetFirstSeenTimes, allSnippets) {
        val map = HashMap<String, Long>(allSnippets.size)
        for (s in allSnippets) {
            val time = uiState.snippetFirstSeenTimes[s]
            if (time != null && time > 0L) {
                map[s] = time
            }
        }
        val missing = allSnippets.filter { !map.containsKey(it) }
        if (missing.isNotEmpty()) {
            val missingSet = missing.toSet()
            for (photo in uiState.photos) {
                val photoTime = if (photo.snippetsAddedTime > 0L) photo.snippetsAddedTime else photo.date
                for (s in photo.snippets) {
                    if (missingSet.contains(s)) {
                        val current = map[s]
                        if (current == null || photoTime < current) {
                            map[s] = photoTime
                        }
                    }
                }
            }
        }
        map
    }

    val monthFormat = remember { java.text.SimpleDateFormat("MMM, yyyy", java.util.Locale.getDefault()) }

    val azSnippets = remember(allSnippets) {
        allSnippets.filter { snippet ->
            val firstLetter = snippet.firstOrNull { it.isLetter() }?.uppercaseChar()
            firstLetter != null || (!viewModel.containsEmoji(snippet) && snippet.any { it.isDigit() })
        }
    }

    val filteredSnippets = remember(allSnippets, uiState.snippetSortType, azSnippets) {
        when (uiState.snippetSortType) {
            SnippetSortType.AZ -> azSnippets
            SnippetSortType.Emoji -> allSnippets.filter { viewModel.containsEmoji(it) }
            SnippetSortType.Emoticons -> allSnippets.filter { viewModel.containsEmoticon(it) }
            else -> allSnippets
        }
    }

    val isOld = uiState.snippetSortType == SnippetSortType.Old

    val grouped = remember(filteredSnippets, snippetCreationDates, monthFormat) {
        filteredSnippets.groupBy { snippet ->
            val time = snippetCreationDates[snippet] ?: 0L
            monthFormat.format(java.util.Date(time))
        }
    }

    val groupTimestamps = remember(grouped, snippetCreationDates) {
        grouped.mapValues { (_, snips) ->
            snips.minOfOrNull { snippetCreationDates[it] ?: 0L } ?: 0L
        }
    }

    val sortedKeys = remember(grouped, isOld, groupTimestamps) {
        if (isOld) {
            grouped.keys.sortedBy { groupTimestamps[it] ?: 0L }
        } else {
            grouped.keys.sortedByDescending { groupTimestamps[it] ?: 0L }
        }
    }

    val sortedGroupedSnippets = remember(grouped, isOld, snippetCreationDates) {
        grouped.mapValues { (_, list) ->
            if (isOld) {
                list.sortedBy { snippetCreationDates[it] ?: 0L }
            } else {
                list.sortedByDescending { snippetCreationDates[it] ?: 0L }
            }
        }
    }

    val isContentLoading = uiState.isInitialLoading && uiState.photos.isEmpty()
    val isListEmpty = filteredSnippets.isEmpty()

    if (isContentLoading) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp)
                .padding(top = topPadding, bottom = bottomPadding),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp
            )
        }
    } else if (isListEmpty) {
        if (topHeader != null) {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(top = topPadding)
            ) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    topHeader()
                }
                EmptyFilterState(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = bottomPadding)
                )
            }
        } else {
            EmptyFilterState(modifier = modifier.padding(top = topPadding, bottom = bottomPadding))
        }
    } else {
        val density = LocalDensity.current
        val containerWidthPx = LocalWindowInfo.current.containerSize.width
        val maxContentWidth = if (containerWidthPx > 0) {
            (with(density) { containerWidthPx.toDp() } - 32.dp).coerceAtLeast(180.dp)
        } else {
            360.dp
        }
        val textMeasurer = rememberTextMeasurer(cacheSize = 256)
        val chipTextStyle = getSnippetTextStyle(
            MaterialTheme.typography.bodyMedium.copy(
                fontFamily = com.android.snippets.ui.theme.LocalAppFontFamily.current,
                fontWeight = FontWeight.SemiBold
            )
        )
        val selectedFilterSet = remember(uiState.selectedFilterSnippets) {
            uiState.selectedFilterSnippets.mapTo(HashSet(uiState.selectedFilterSnippets.size)) { it.lowercase() }
        }
        val onToggleSnippet = remember(viewModel, haptic, onSnippetClick) {
            { snippet: String ->
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                if (onSnippetClick != null) {
                    onSnippetClick(snippet)
                } else {
                    viewModel.toggleFilterSnippet(snippet)
                }
            }
        }

        val entries = remember(
            uiState.snippetSortType,
            azSnippets,
            sortedKeys,
            sortedGroupedSnippets,
            maxContentWidth,
            chipTextStyle,
            density
        ) {
            val sections: List<Pair<String, List<String>>> = if (uiState.snippetSortType == SnippetSortType.AZ) {
                val snippetComparator = Comparator<String> { a, b ->
                    val cleanA = a.dropWhile { !it.isLetter() }
                    val cleanB = b.dropWhile { !it.isLetter() }
                    val res = cleanA.compareTo(cleanB, ignoreCase = true)
                    if (res != 0) res else a.compareTo(b, ignoreCase = true)
                }
                val groupedByChar = azSnippets.groupBy { snippet ->
                    snippet.firstOrNull { it.isLetter() }?.uppercaseChar() ?: '#'
                }.mapValues { (_, list) -> list.sortedWith(snippetComparator) }
                val sortedChars = groupedByChar.keys.sortedWith { a, b ->
                    if (a == '#') 1 else if (b == '#') -1 else a.compareTo(b)
                }
                sortedChars.map { ch -> ch.toString() to (groupedByChar[ch] ?: emptyList()) }
            } else {
                sortedKeys.map { key -> key to (sortedGroupedSnippets[key] ?: emptyList()) }
            }

            val chipGap = 12.dp
            val chipExtraWidth = 34.dp
            val list = ArrayList<SnippetListEntry>(sections.size * 3)
            val prefix = uiState.snippetSortType.name.lowercase()

            sections.forEachIndexed { sectionIndex, (title, snippetsInGroup) ->
                if (snippetsInGroup.isEmpty()) return@forEachIndexed
                list.add(
                    SnippetListEntry.Header(
                        key = "${prefix}_hdr_$title",
                        title = title,
                        isFirst = sectionIndex == 0
                    )
                )

                val rows = mutableListOf<List<String>>()
                var currentRow = mutableListOf<String>()
                var currentWidth = 0.dp

                for (snippet in snippetsInGroup) {
                    val textWidthDp = with(density) {
                        textMeasurer.measure(snippet, chipTextStyle).size.width.toDp()
                    }
                    val chipWidth = textWidthDp + chipExtraWidth
                    val neededWidth = if (currentRow.isEmpty()) chipWidth else chipGap + chipWidth

                    if (currentRow.isNotEmpty() &&
                        (currentRow.size >= 4 || currentWidth + neededWidth > maxContentWidth)
                    ) {
                        rows.add(currentRow)
                        currentRow = mutableListOf(snippet)
                        currentWidth = chipWidth
                    } else {
                        currentRow.add(snippet)
                        currentWidth += neededWidth
                    }
                }
                if (currentRow.isNotEmpty()) {
                    rows.add(currentRow)
                }

                rows.forEachIndexed { rowIndex, rowSnippets ->
                    list.add(
                        SnippetListEntry.ChipRow(
                            key = "${prefix}_row_${title}_$rowIndex",
                            snippets = rowSnippets,
                            bottomPadding = if (rowIndex == rows.lastIndex) 0.dp else 12.dp
                        )
                    )
                }
            }
            list
        }

        LazyColumn(
            state = effectiveListState,
            overscrollEffect = overscrollEffect,
            cacheWindow = LazyLayoutCacheWindow(ahead = 320.dp, behind = 160.dp, isNonScrollCachingEnabled = true),
            modifier = modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topPadding + 8.dp, bottom = 8.dp)
        ) {
            if (topHeader != null) {
                item(key = "top_header", contentType = "top_header") {
                    topHeader()
                }
            }
            itemsIndexed(
                items = entries,
                key = { _, entry -> entry.key },
                contentType = { _, entry ->
                    when (entry) {
                        is SnippetListEntry.Header -> "header"
                        is SnippetListEntry.ChipRow -> "chip_row"
                    }
                }
            ) { _, entry ->
                when (entry) {
                    is SnippetListEntry.Header -> {
                        SectionHeader(
                            title = entry.title,
                            modifier = Modifier.padding(top = if (entry.isFirst) 4.dp else 16.dp, bottom = 8.dp)
                        )
                    }
                    is SnippetListEntry.ChipRow -> {
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = entry.bottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            entry.snippets.forEach { snippet ->
                                key(snippet) {
                                    val isSelected = selectedFilterSet.contains(snippet.lowercase())
                                    SnippetFilterChip(
                                        snippet = snippet,
                                        isSelected = isSelected,
                                        textStyle = chipTextStyle,
                                        onToggle = onToggleSnippet
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "bottom_spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.navigationBarsPadding())
                Spacer(modifier = Modifier.height(16.dp + bottomPadding))
            }
        }
    }
}

@Composable
private fun SnippetFilterChip(
    snippet: String,
    isSelected: Boolean,
    textStyle: TextStyle,
    onToggle: (String) -> Unit
) {
    FilterChip(
        selected = isSelected,
        onClick = { onToggle(snippet) },
        label = {
            Text(
                text = snippet,
                style = textStyle,
                maxLines = 1,
                softWrap = false
            )
        },
        shapes = FilterChipDefaults.shapes(shape = RoundedCornerShape(12.dp)),
        leadingIcon = {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.TextSnippet,
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize)
            )
        }
    )
}
