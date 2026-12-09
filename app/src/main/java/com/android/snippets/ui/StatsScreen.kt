package com.android.snippets.ui

import android.content.Intent
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.components.SectionHeader
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.StatsViewModel

/**
 * Snippet stats and fun insights screen composable redesigned with segmented lists.
 */
@Composable
fun StatsScreen(viewModel: StatsViewModel) {
    val haptic = LocalHapticFeedback.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val onOpenSearch: (String) -> Unit = { query ->
        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
        val intent = Intent(context, SearchActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("search_query", query)
        }
        context.startActivity(intent)
    }

    val insightItems = remember(uiState) {
        listOf(
            "Photos" to uiState.totalPhotos.toString(),
            "Snippets" to uiState.uniqueSnippetsCount.toString(),
            "Photo upload streak" to "${uiState.currentStreakDays} Days",
            "Photos this month" to uiState.photosThisMonthCount.toString(),
            "Snippets this month" to uiState.newSnippetsThisMonthCount.toString(),
            "Photo upload max streak" to "${uiState.longestStreakDays} Days"
        )
    }

    val ratingList = remember { listOf(5, 4, 3, 2, 1, 0) }
    val topLocations = uiState.topLocations

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                SmallFlexibleAppBar(
                    title = "Stats",
                    onNavigationClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        backDispatcher?.onBackPressed() ?: (context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed() ?: (context as? ComponentActivity)?.finish()
                    },
                    scrollBehavior = scrollBehavior,
                    scrollableState = scrollState
                )
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                            .padding(
                                top = innerPadding.calculateTopPadding(),
                                bottom = innerPadding.calculateBottomPadding() + 24.dp,
                                start = 16.dp,
                                end = 16.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                    // --- INSIGHTS SECTION ---
                    SectionHeader(
                        title = "Insights",
                        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                    )

                    insightItems.forEachIndexed { index, (previousLabel, value) ->
                        ExpressiveSegmentedListItem(
                            index = index,
                            count = insightItems.size,
                            label = value,
                            subtext = previousLabel,
                            labelFontWeight = FontWeight.Bold,
                            subtextFontWeight = FontWeight.SemiBold,
                            onClick = {}
                        )
                    }

                    // --- RATINGS SECTION ---
                    SectionHeader(
                        title = "Ratings",
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )

                    ratingList.forEachIndexed { index, r ->
                        val count = uiState.ratingCounts.getOrElse(r) { 0 }
                        val ratingLabel = if (r == 1) "1 star" else "$r stars"
                        ExpressiveSegmentedListItem(
                            index = index,
                            count = ratingList.size,
                            label = count.toString(),
                            subtext = ratingLabel,
                            labelFontWeight = FontWeight.Bold,
                            subtextFontWeight = FontWeight.SemiBold,
                            trailingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search $ratingLabel",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = { onOpenSearch(ratingLabel) }
                        )
                    }

                    // --- LOCATION SECTION ---
                    SectionHeader(
                        title = "Location",
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )

                    if (topLocations.isEmpty()) {
                        EmptyLocationState()
                    } else {
                        topLocations.forEachIndexed { index, (name, count) ->
                            ExpressiveSegmentedListItem(
                                index = index,
                                count = topLocations.size,
                                label = count.toString(),
                                subtext = name,
                                labelFontWeight = FontWeight.Bold,
                                subtextFontWeight = FontWeight.SemiBold,
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Search $name",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = { onOpenSearch(name) }
                            )
                        }
                    }
                }
            }
        }
    }
}
