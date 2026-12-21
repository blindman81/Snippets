package com.android.snippets.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.SectionHeader
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TipsScreen() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val tapGestureTips = remember {
        listOf(
            "Tap Home navigation bar icon to go to top",
            "Tap Edit box navigation bar icon to redirect to Home and invoke media picker to add photos",
            "Tap Search navigation bar icon to enter search view",
            "Tap Shots navigation bar icon to open a random live shot",
            "Tap More navigation bar icon to add a box in Home"
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SmallFlexibleAppBar(
                title = "Tips",
                onNavigationClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    backDispatcher?.onBackPressed()
                        ?: (context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
                        ?: (context as? ComponentActivity)?.finish()
                },
                scrollBehavior = scrollBehavior,
                scrollableState = scrollState
            )
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) { innerPadding ->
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
            SectionHeader(
                title = "Tap gestures",
                startPadding = 8.dp,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
            )

            tapGestureTips.forEachIndexed { index, tip ->
                ExpressiveSegmentedListItem(
                    index = index,
                    count = tapGestureTips.size,
                    label = tip,
                    labelMaxLines = 3,
                    onClick = null
                )
            }
        }
    }
}
