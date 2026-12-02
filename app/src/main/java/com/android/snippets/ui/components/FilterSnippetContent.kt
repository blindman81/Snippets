package com.android.snippets.ui.components

import android.view.View
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import com.android.snippets.ui.EmptyFilterState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
    uiState: SnippetsUiState = viewModel.uiState.collectAsStateWithLifecycle().value
) {
    val view = LocalView.current
    val internalListState = rememberLazyListState()
    val effectiveListState = lazyListState ?: internalListState

    val photosInTab = remember(uiState.photos, uiState.filteringCategory) {
        val cat = uiState.filteringCategory ?: "Library"
        PhotoSearchHelper.filterPhotosByTab(uiState.photos, cat)
    }

    val allSnippets = remember(photosInTab) {
        val set = LinkedHashSet<String>()
        for (photo in photosInTab) {
            set.addAll(photo.snippets)
        }
        set.toList()
    }

    val snippetPhotoCounts = remember(photosInTab, allSnippets) {
        val counts = HashMap<String, Int>(allSnippets.size)
        for (s in allSnippets) {
            counts[s] = 0
        }
        val canonicalMap = allSnippets.associateBy { it.lowercase() }
        for (photo in photosInTab) {
            val seenInPhoto = HashSet<String>()
            for (s in photo.snippets) {
                val canon = canonicalMap[s.lowercase()] ?: s
                if (seenInPhoto.add(canon)) {
                    counts[canon] = (counts[canon] ?: 0) + 1
                }
            }
        }
        counts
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
                .heightIn(min = 180.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp
            )
        }
    } else if (isListEmpty) {
        EmptyFilterState(modifier = modifier)
    } else {
        val density = LocalDensity.current
        val containerWidthPx = LocalWindowInfo.current.containerSize.width
        val maxContentWidth = if (containerWidthPx > 0) {
            (with(density) { containerWidthPx.toDp() } - 48.dp).coerceAtLeast(180.dp)
        } else {
            360.dp
        }
        val textMeasurer = rememberTextMeasurer(cacheSize = 256)
        val chipTextStyle = getSnippetTextStyle(
            MaterialTheme.typography.bodyMedium.copy(
                fontFamily = com.android.snippets.ui.theme.GoogleSansFlexRound,
                fontWeight = FontWeight.SemiBold
            )
        )
        val badgeTextStyle = MaterialTheme.typography.labelSmall.copy(
            fontFamily = com.android.snippets.ui.theme.GoogleSansFlexRound,
            fontWeight = FontWeight.Bold
        )
        val alwaysShowPhotoCount = uiState.showSnippetPhotoCount
        val chipColors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
        )
        val unselectedBorder = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = false,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = Color.Transparent
        )
        val selectedBorder = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = true,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = Color.Transparent
        )
        val selectedFilterSet = remember(uiState.selectedFilterSnippets) {
            uiState.selectedFilterSnippets.mapTo(HashSet(uiState.selectedFilterSnippets.size)) { it.lowercase() }
        }
        val onToggleSnippet = remember(viewModel, view) {
            { snippet: String ->
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                viewModel.toggleFilterSnippet(snippet)
            }
        }

        val entries = remember(
            uiState.snippetSortType,
            azSnippets,
            sortedKeys,
            sortedGroupedSnippets,
            maxContentWidth,
            chipTextStyle,
            badgeTextStyle,
            alwaysShowPhotoCount,
            if (alwaysShowPhotoCount) snippetPhotoCounts else null,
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
            val chipExtraWidth = 28.dp
            val list = ArrayList<SnippetListEntry>(sections.size * 3)
            val prefix = if (uiState.snippetSortType == SnippetSortType.AZ) "az" else "grp"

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
                    val count = snippetPhotoCounts[snippet] ?: 0
                    val badgeExtraWidth = if (alwaysShowPhotoCount && count > 0) {
                        val badgeTextWidthDp = with(density) {
                            textMeasurer.measure(count.toString(), badgeTextStyle).size.width.toDp()
                        }
                        6.dp + 12.dp + badgeTextWidthDp
                    } else {
                        0.dp
                    }
                    val chipWidth = textWidthDp + chipExtraWidth + badgeExtraWidth
                    val neededWidth = if (currentRow.isEmpty()) chipWidth else chipGap + chipWidth

                    if (currentRow.isNotEmpty() && (currentRow.size >= 4 || currentWidth + neededWidth > maxContentWidth)) {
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
            cacheWindow = LazyLayoutCacheWindow(ahead = 320.dp, behind = 160.dp, isNonScrollCachingEnabled = true),
            modifier = modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
        ) {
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
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = com.android.snippets.ui.theme.GoogleSansFlexRound,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.primary,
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
                                val isSelected = selectedFilterSet.contains(snippet.lowercase())
                                val count = snippetPhotoCounts[snippet] ?: 0
                                SnippetFilterChip(
                                    snippet = snippet,
                                    isSelected = isSelected,
                                    count = count,
                                    alwaysShowPhotoCount = alwaysShowPhotoCount,
                                    textStyle = chipTextStyle,
                                    badgeTextStyle = badgeTextStyle,
                                    colors = chipColors,
                                    border = if (isSelected) selectedBorder else unselectedBorder,
                                    onToggle = onToggleSnippet
                                )
                            }
                        }
                    }
                }
            }
            item(key = "bottom_spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.navigationBarsPadding())
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

private val ChipExpandEnterTransition = expandHorizontally(
    animationSpec = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    ),
    expandFrom = Alignment.Start
) + fadeIn(
    animationSpec = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
)

@Composable
private fun SnippetFilterChip(
    snippet: String,
    isSelected: Boolean,
    count: Int,
    alwaysShowPhotoCount: Boolean,
    textStyle: TextStyle,
    badgeTextStyle: TextStyle,
    colors: SelectableChipColors,
    border: BorderStroke?,
    onToggle: (String) -> Unit
) {
    val initialCheckVisible = remember { isSelected }
    val initialBadgeVisible = remember { isSelected && count > 0 }
    var hasEverBeenSelected by remember { mutableStateOf(isSelected) }
    if (isSelected && !hasEverBeenSelected) {
        hasEverBeenSelected = true
    }

    FilterChip(
        selected = isSelected,
        onClick = { onToggle(snippet) },
        label = {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasEverBeenSelected) {
                    val checkVisibleState = remember {
                        MutableTransitionState(initialCheckVisible)
                    }
                    checkVisibleState.targetState = isSelected
                    AnimatedVisibility(
                        visibleState = checkVisibleState,
                        enter = ChipExpandEnterTransition,
                        exit = ExitTransition.None
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                    }
                }
                Text(
                    text = snippet,
                    style = textStyle,
                    maxLines = 1
                )
                if (alwaysShowPhotoCount) {
                    if (count > 0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        SnippetCountBadge(
                            count = count,
                            isSelected = isSelected,
                            textStyle = badgeTextStyle
                        )
                    }
                } else if (hasEverBeenSelected) {
                    val badgeVisible = isSelected && count > 0
                    val badgeVisibleState = remember {
                        MutableTransitionState(initialBadgeVisible)
                    }
                    badgeVisibleState.targetState = badgeVisible
                    AnimatedVisibility(
                        visibleState = badgeVisibleState,
                        enter = ChipExpandEnterTransition,
                        exit = ExitTransition.None
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(modifier = Modifier.width(6.dp))
                            SnippetCountBadge(
                                count = count,
                                isSelected = true,
                                textStyle = badgeTextStyle
                            )
                        }
                    }
                }
            }
        },
        leadingIcon = null,
        shape = RoundedCornerShape(8.dp),
        colors = colors,
        border = border
    )
}

@Composable
private fun SnippetCountBadge(
    count: Int,
    isSelected: Boolean,
    textStyle: TextStyle
) {
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
    }
    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = count.toString(),
            style = textStyle,
            color = contentColor
        )
    }
}
