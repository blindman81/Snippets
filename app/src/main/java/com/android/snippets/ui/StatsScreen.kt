@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.android.snippets.ui

import com.ln.android.snippets.R
import androidx.compose.ui.res.painterResource

import android.content.Intent
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.M3IconButton
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.components.SectionHeader
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.StatsShareCard
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.StatsViewModel
import kotlinx.coroutines.launch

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
    val coroutineScope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val onShareSection: (String, List<Triple<String, String, Int?>>) -> Unit = { title, items ->
        coroutineScope.launch {
            StatsShareCard.shareSectionStats(
                context = context,
                sectionTitle = title,
                items = items,
                profileName = viewModel.profileName,
                profilePhotoUri = viewModel.profilePhotoUri,
                colorScheme = colorScheme
            )
        }
    }
    val onOpenSearch: (String) -> Unit = { query ->
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        val intent = Intent(context, SearchActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("search_query", query)
        }
        context.startActivity(intent)
    }

    val insightItems = remember(uiState) {
        listOf(
            Triple("Photos", uiState.totalPhotos.toString(), R.drawable.ic_photo),
            Triple("Snippets", uiState.uniqueSnippetsCount.toString(), R.drawable.ic_text_snippet_outlined),
            Triple("Live shot likes", uiState.liveShotLikesCount.toString(), R.drawable.ic_favorite),
            Triple("Most used Snippet", uiState.mostUsedSnippet?.let { "$it - ${uiState.mostUsedSnippetCount}" } ?: "None", R.drawable.ic_event_repeat),
            Triple("Photos this month", uiState.photosThisMonthCount.toString(), R.drawable.ic_calendar_month),
            Triple("Snippets this month", uiState.newSnippetsThisMonthCount.toString(), R.drawable.ic_calendar_month),
            Triple("Most used Snippet this month", uiState.mostUsedSnippetThisMonth?.let { "$it - ${uiState.mostUsedSnippetThisMonthCount}" } ?: "None", R.drawable.ic_event_repeat),
            Triple("Photo upload streak", "${uiState.currentStreakDays} Days", R.drawable.ic_event_available),
            Triple("Photo upload max streak", "${uiState.longestStreakDays} Days", R.drawable.ic_event_available)
        )
    }

    val ratingItems = remember(uiState) {
        listOf(
            Triple("Half star", uiState.halfStarCount, R.drawable.ic_star_half),
            Triple("Full star", uiState.fullStarCount, R.drawable.ic_star_filled)
        )
    }
    val topLocations = uiState.topLocations

    var showShareSectionDialog by remember { mutableStateOf(false) }
    var selectedShareSection by remember { mutableStateOf("Insights") }
    val shareSections = remember { listOf("Insights", "Ratings", "Location") }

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
                    actions = {
                        M3IconButton(
                            onClick = {
                                selectedShareSection = "Insights"
                                showShareSectionDialog = true
                            },
                            icon = R.drawable.ic_share_outlined,
                            contentDescription = "Share stats",
                            containerSize = IconButtonDefaults.smallContainerSize(
                                IconButtonDefaults.IconButtonWidthOption.Uniform
                            ),
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                )
            },
            containerColor = MaterialTheme.colorScheme.surface
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                            .adaptiveContentWidth()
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

                    insightItems.forEachIndexed { index, (previousLabel, value, iconRes) ->
                        ExpressiveSegmentedListItem(
                            index = index,
                            count = insightItems.size,
                            label = value,
                            icon = iconRes,
                            subtext = previousLabel,
                            onClick = {}
                        )
                    }

                    // --- RATINGS SECTION ---
                    SectionHeader(
                        title = "Ratings",
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )

                    ratingItems.forEachIndexed { index, (ratingLabel, count, iconRes) ->
                        ExpressiveSegmentedListItem(
                            index = index,
                            count = ratingItems.size,
                            label = count.toString(),
                            icon = iconRes,
                            subtext = ratingLabel,
                            trailingContent = {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_search),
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
                                icon = R.drawable.ic_location_on_outlined,
                                subtext = name,
                                trailingContent = {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_search),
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

    if (showShareSectionDialog) {
        AlertDialog(
            onDismissRequest = { showShareSectionDialog = false },
            title = {
                Text(
                    text = "Select section",
                    fontFamily = LocalAppFontFamily.current
                )
            },
            text = {
                Column(modifier = Modifier.selectableGroup()) {
                    shareSections.forEach { section ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .selectable(
                                    selected = selectedShareSection == section,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        selectedShareSection = section
                                    },
                                    role = Role.RadioButton
                                )
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedShareSection == section,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = section,
                                style = MaterialTheme.typography.bodyLarge,
                                fontFamily = LocalAppFontFamily.current
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        showShareSectionDialog = false
                        val shareItems = when (selectedShareSection) {
                            "Insights" -> insightItems.map { (label, value, iconRes) -> Triple(value, label, iconRes) }
                            "Ratings" -> ratingItems.map { (ratingLabel, count, iconRes) -> Triple(count.toString(), ratingLabel, iconRes) }
                            else -> topLocations.map { (name, count) -> Triple(count.toString(), name, R.drawable.ic_location_on_outlined) }
                        }
                        onShareSection(selectedShareSection, shareItems)
                    }
                ) {
                    Text(
                        text = "Share",
                        fontFamily = LocalAppFontFamily.current
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        showShareSectionDialog = false
                    }
                ) {
                    Text(
                        text = "Cancel",
                        fontFamily = LocalAppFontFamily.current
                    )
                }
            }
        )
    }
}
