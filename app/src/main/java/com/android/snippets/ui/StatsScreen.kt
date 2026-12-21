package com.android.snippets.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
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
    val onShareSection: (String, List<Pair<String, String>>) -> Unit = { title, items ->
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
            "Photos" to uiState.totalPhotos.toString(),
            "Snippets" to uiState.uniqueSnippetsCount.toString(),
            "Most used Snippet" to (uiState.mostUsedSnippet?.let { "$it - ${uiState.mostUsedSnippetCount}" } ?: "None"),
            "Photos this month" to uiState.photosThisMonthCount.toString(),
            "Snippets this month" to uiState.newSnippetsThisMonthCount.toString(),
            "Most used Snippet this month" to (uiState.mostUsedSnippetThisMonth?.let { "$it - ${uiState.mostUsedSnippetThisMonthCount}" } ?: "None"),
            "Photo upload streak" to "${uiState.currentStreakDays} Days",
            "Photo upload max streak" to "${uiState.longestStreakDays} Days"
        )
    }

    val ratingList = remember { listOf(5, 4, 3, 2, 1, 0) }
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
                    scrollableState = scrollState,
                    actions = {
                        M3IconButton(
                            onClick = {
                                selectedShareSection = "Insights"
                                showShareSectionDialog = true
                            },
                            icon = Icons.Rounded.Share,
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
            containerColor = MaterialTheme.colorScheme.surfaceContainer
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

                    insightItems.forEachIndexed { index, (previousLabel, value) ->
                        ExpressiveSegmentedListItem(
                            index = index,
                            count = insightItems.size,
                            label = value,
                            subtext = previousLabel,
                            labelFontWeight = FontWeight.SemiBold,
                            subtextFontWeight = FontWeight.Medium,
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
                            labelFontWeight = FontWeight.SemiBold,
                            subtextFontWeight = FontWeight.Medium,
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
                                labelFontWeight = FontWeight.SemiBold,
                                subtextFontWeight = FontWeight.Medium,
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

    if (showShareSectionDialog) {
        AlertDialog(
            onDismissRequest = { showShareSectionDialog = false },
            title = {
                Text(
                    text = "Select section",
                    fontFamily = LocalAppFontFamily.current,
                    fontWeight = FontWeight.SemiBold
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
                            "Insights" -> insightItems.map { (label, value) -> value to label }
                            "Ratings" -> ratingList.map { r ->
                                val count = uiState.ratingCounts.getOrElse(r) { 0 }
                                val ratingLabel = if (r == 1) "1 star" else "$r stars"
                                count.toString() to ratingLabel
                            }
                            else -> topLocations.map { (name, count) -> count.toString() to name }
                        }
                        onShareSection(selectedShareSection, shareItems)
                    }
                ) {
                    Text(
                        text = "Share",
                        fontFamily = LocalAppFontFamily.current,
                        fontWeight = FontWeight.SemiBold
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
                        fontFamily = LocalAppFontFamily.current,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }
}
