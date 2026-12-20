package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationItemIconPosition
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarArrangement
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.ln.android.snippets.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Primary top-level destinations hosted in the M3 Expressive Navigation Bar.
 */
enum class AppTab(val label: String) {
    HOME("Home"),
    EDIT_BOX("Edit box"),
    SEARCH("Search"),
    SHOTS("Shots"),
    MORE("More")
}

/**
 * Material 3 Expressive [ShortNavigationBar] displaying the top-level destinations with filled
 * icons when selected and outlined icons when unselected.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SnippetsNavigationBar(
    currentTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    windowSizeClass: WindowSizeClass?,
    onTabDoubleTapped: ((AppTab) -> Unit)? = null,
    hasActiveSnippetFilter: Boolean = false,
    isSearchActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val doubleTapTimeoutMillis = LocalViewConfiguration.current.doubleTapTimeoutMillis
    var pendingHomeTapJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(currentTab) {
        if (currentTab != AppTab.HOME) {
            pendingHomeTapJob?.cancel()
            pendingHomeTapJob = null
        }
    }
    val navigationBarColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val isCompact = windowSizeClass == null || windowSizeClass.widthSizeClass == WindowWidthSizeClass.Compact
    val arrangement = if (isCompact) {
        ShortNavigationBarArrangement.EqualWeight
    } else {
        ShortNavigationBarArrangement.Centered
    }
    val iconPosition = if (isCompact) {
        NavigationItemIconPosition.Top
    } else {
        NavigationItemIconPosition.Start
    }

    ShortNavigationBar(
        modifier = modifier,
        containerColor = navigationBarColor,
        arrangement = arrangement
    ) {
        AppTab.entries.forEach { tab ->
            val selected = currentTab == tab
            ShortNavigationBarItem(
                selected = selected,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    if (tab == AppTab.HOME && selected && onTabDoubleTapped != null) {
                        if (pendingHomeTapJob?.isActive == true) {
                            pendingHomeTapJob?.cancel()
                            pendingHomeTapJob = null
                            onTabDoubleTapped(tab)
                        } else {
                            pendingHomeTapJob = coroutineScope.launch {
                                delay(doubleTapTimeoutMillis)
                                pendingHomeTapJob = null
                                onTabSelected(tab)
                            }
                        }
                    } else {
                        pendingHomeTapJob?.cancel()
                        pendingHomeTapJob = null
                        onTabSelected(tab)
                    }
                },
                iconPosition = iconPosition,
                icon = {
                    NavigationTabIcon(
                        tab = tab,
                        selected = selected,
                        hasActiveSnippetFilter = hasActiveSnippetFilter,
                        isSearchActive = isSearchActive
                    )
                },
                label = {
                    Text(
                        text = tab.label,
                        fontFamily = LocalAppFontFamily.current,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}

/**
 * Material 3 Expressive [WideNavigationRail] displaying the top-level destinations along the
 * leading edge on tablets and unfolded foldables. Supports toggling between collapsed and expanded
 * states using the header menu button.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SnippetsNavigationRail(
    currentTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    hasActiveSnippetFilter: Boolean = false,
    isSearchActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val railState = rememberWideNavigationRailState()
    val isExpanded = railState.targetValue == WideNavigationRailValue.Expanded

    WideNavigationRail(
        modifier = modifier,
        state = railState,
        colors = WideNavigationRailDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        header = {
            IconButton(
                modifier = Modifier
                    .padding(start = 24.dp)
                    .semantics {
                        stateDescription = if (railState.currentValue == WideNavigationRailValue.Expanded) {
                            "Expanded"
                        } else {
                            "Collapsed"
                        }
                    },
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    scope.launch {
                        if (isExpanded) {
                            railState.collapse()
                        } else {
                            railState.expand()
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = if (isExpanded) {
                        Icons.AutoMirrored.Rounded.MenuOpen
                    } else {
                        Icons.Rounded.Menu
                    },
                    contentDescription = if (isExpanded) "Collapse navigation rail" else "Expand navigation rail"
                )
            }
        }
    ) {
        AppTab.entries.forEach { tab ->
            val selected = currentTab == tab
            WideNavigationRailItem(
                railExpanded = isExpanded,
                selected = selected,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onTabSelected(tab)
                },
                icon = {
                    NavigationTabIcon(
                        tab = tab,
                        selected = selected,
                        hasActiveSnippetFilter = hasActiveSnippetFilter,
                        isSearchActive = isSearchActive
                    )
                },
                label = {
                    Text(
                        text = tab.label,
                        fontFamily = LocalAppFontFamily.current,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}

@Composable
private fun NavigationTabIcon(
    tab: AppTab,
    selected: Boolean,
    hasActiveSnippetFilter: Boolean,
    isSearchActive: Boolean
) {
    when (tab) {
        AppTab.HOME -> {
            val homeIcon = @Composable {
                Icon(
                    painter = painterResource(
                        id = if (selected) R.drawable.ic_home_rounded_filled
                        else R.drawable.ic_home_rounded_outlined
                    ),
                    contentDescription = tab.label
                )
            }
            if (hasActiveSnippetFilter) {
                BadgedBox(
                    badge = {
                        Badge()
                    }
                ) {
                    homeIcon()
                }
            } else {
                homeIcon()
            }
        }
        AppTab.EDIT_BOX -> Icon(
            painter = painterResource(
                id = if (selected) R.drawable.ic_box_edit else R.drawable.ic_box_edit_outlined
            ),
            contentDescription = tab.label
        )
        AppTab.SEARCH -> if (isSearchActive) {
            Icon(
                painter = painterResource(id = R.drawable.ic_search_success),
                contentDescription = tab.label
            )
        } else {
            Icon(
                imageVector = if (selected) Icons.Rounded.Search else Icons.Outlined.Search,
                contentDescription = tab.label
            )
        }
        AppTab.SHOTS -> Icon(
            painter = painterResource(
                id = if (selected) R.drawable.ic_cards_stack_filled
                else R.drawable.ic_cards_stack_outlined
            ),
            contentDescription = tab.label
        )
        AppTab.MORE -> Icon(
            painter = painterResource(id = R.drawable.ic_more_horiz_filled),
            contentDescription = tab.label
        )
    }
}
