package com.android.snippets.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.android.snippets.logic.BoxManager
import com.android.snippets.model.Photo
import com.android.snippets.ui.components.ShotCarouselsContainer
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.viewmodel.ShotsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YourShotsScreen(viewModel: ShotsViewModel) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val totalLiveShotsCount = remember(viewModel.photos) {
        viewModel.getTotalLiveShotsCount()
    }
    val subtitle = if (totalLiveShotsCount == 1) "1 live shot" else "$totalLiveShotsCount live shots"

    val boxGroups = remember(
        viewModel.photos,
        viewModel.userBoxes,
        viewModel.boxIcons,
        viewModel.boxNames,
        viewModel.boxOrder
    ) {
        val orderedKeys = listOf("Home") + BoxManager.computeOrderedBoxes(viewModel.boxOrder, viewModel.userBoxes)
        val grouped = linkedMapOf<String, MutableList<Photo>>()
        viewModel.liveShots
            .sortedByDescending { it.date }
            .forEach { photo ->
                val primaryBox = photo.collections.map { it.trim() }.firstOrNull { it.isNotBlank() } ?: "Home"
                val normalizedKey = if (primaryBox == "Box" || primaryBox == "Home") "Home" else primaryBox
                grouped.getOrPut(normalizedKey) { mutableListOf() }.add(photo)
            }
        val orderedEntries = orderedKeys.mapNotNull { key ->
            grouped.remove(key)?.let { key to it }
        } + grouped.entries.map { it.key to it.value }
        orderedEntries.map { (boxKey, photos) ->
            val boxId = BoxManager.getBoxId(
                box = boxKey,
                userBoxes = viewModel.userBoxes,
                boxIcons = viewModel.boxIcons,
                boxNames = viewModel.boxNames
            )
            boxId to photos.toList()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SmallFlexibleAppBar(
                title = "Your Shots",
                subtitle = subtitle,
                onNavigationClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    backDispatcher?.onBackPressed()
                        ?: (context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
                        ?: (context as? ComponentActivity)?.finish()
                },
                scrollBehavior = scrollBehavior
            )
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            if (boxGroups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    PremiumEmptyState(
                        icon = Icons.Rounded.AddPhotoAlternate
                    )
                }
            } else {
                ShotCarouselsContainer(
                    monthlyGroups = boxGroups,
                    likeCounts = viewModel.shotLikeCounts,
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 16.dp,
                        bottom = innerPadding.calculateBottomPadding() + 16.dp
                    ),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
