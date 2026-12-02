package com.android.snippets.ui

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.snippets.ui.components.AppBar
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.LocalHazeState
import com.android.snippets.ui.theme.GoogleSansFlexRound
import com.android.snippets.ui.util.HazeBlurController
import com.android.snippets.viewmodel.StatsViewModel
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * Snippet stats and fun insights screen composable redesigned with segmented lists.
 */
@Composable
fun StatsScreen(viewModel: StatsViewModel) {
    val view = LocalView.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val scrollState = rememberScrollState()
    val isScrolled by remember { derivedStateOf { scrollState.value > 0 } }
    val isHazeEnabled = HazeBlurController.isHazeEnabled
    val hazeState = if (isHazeEnabled) (LocalHazeState.current ?: rememberHazeState()) else null
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val onOpenSearch: (String) -> Unit = { query ->
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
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
            "Photo upload streak" to "${uiState.currentStreakDays}D",
            "Photos this month" to uiState.photosThisMonthCount.toString(),
            "Snippets this month" to uiState.newSnippetsThisMonthCount.toString(),
            "Photo upload max streak" to "${uiState.longestStreakDays}D"
        )
    }

    val ratingList = remember { listOf(5, 4, 3, 2, 1, 0) }
    val topLocations = uiState.topLocations

    CompositionLocalProvider(
        LocalHazeState provides hazeState
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (hazeState != null) Modifier.hazeSource(state = hazeState) else Modifier
                    ),
                topBar = {
                    AppBar(
                        title = "Stats",
                        onNavigationClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
                            backDispatcher?.onBackPressed() ?: (view.context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed() ?: (view.context as? ComponentActivity)?.finish()
                        },
                        navigationIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                        isSpinning = true,
                        isScrolled = isScrolled,
                        leftAlignTitle = true,
                        showDividerOnScroll = true,
                        scrolledColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(
                            top = innerPadding.calculateTopPadding() + 8.dp,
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

                    insightItems.forEachIndexed { index, (label, value) ->
                        ExpressiveSegmentedListItem(
                            index = index,
                            count = insightItems.size,
                            label = label,
                            subtext = value,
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
                        val label = if (r == 1) "1 star" else "$r stars"
                        ExpressiveSegmentedListItem(
                            index = index,
                            count = ratingList.size,
                            label = label,
                            subtext = count.toString(),
                            trailingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search $label",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = { onOpenSearch(label) }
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
                                label = name,
                                subtext = count.toString(),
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

@Composable
private fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(
            fontFamily = GoogleSansFlexRound,
            fontWeight = FontWeight.SemiBold
        ),
        color = color,
        modifier = modifier.padding(start = 8.dp)
    )
}
