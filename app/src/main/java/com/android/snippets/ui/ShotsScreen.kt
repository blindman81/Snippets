package com.android.snippets.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.android.snippets.logic.BoxManager
import com.android.snippets.model.Photo
import com.android.snippets.ui.components.ShotCarouselsContainer
import com.android.snippets.ui.components.StatusBarBrush
import com.android.snippets.ui.components.statusBarBlur
import com.android.snippets.viewmodel.ShotsViewModel

@Composable
fun ShotsScreen(
    viewModel: ShotsViewModel = hiltViewModel(),
    bottomPadding: Dp = 0.dp
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val boxGroups = remember(
        viewModel.otherUsersLiveShots,
        viewModel.photos,
        viewModel.userBoxes,
        viewModel.boxIcons,
        viewModel.boxNames
    ) {
        val qualifying = (viewModel.otherUsersLiveShots + viewModel.liveShots)
            .filter { it.isPublic && !it.name.isNullOrBlank() && it.snippets.isNotEmpty() }
            .distinctBy { it.id }
            .sortedByDescending { it.date }

        val grouped = linkedMapOf<String, MutableList<Photo>>()
        qualifying.forEach { photo ->
            val primaryBox = photo.collections.map { it.trim() }.firstOrNull { it.isNotBlank() } ?: "Home"
            val boxId = BoxManager.getBoxId(
                box = primaryBox,
                userBoxes = viewModel.userBoxes,
                boxIcons = viewModel.boxIcons,
                boxNames = viewModel.boxNames
            )
            grouped.getOrPut(boxId) { mutableListOf() }.add(photo)
        }
        grouped.entries.map { (boxId, photos) -> boxId to photos.toList() }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            if (boxGroups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = statusBarTop,
                            bottom = innerPadding.calculateBottomPadding() + bottomPadding
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    PremiumEmptyState(
                        icon = Icons.Rounded.AddPhotoAlternate
                    )
                }
            } else {
                ShotCarouselsContainer(
                    monthlyGroups = boxGroups,
                    contentPadding = PaddingValues(
                        top = statusBarTop + 16.dp,
                        bottom = innerPadding.calculateBottomPadding() + bottomPadding + 16.dp
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarBlur(statusBarTop = statusBarTop)
                )
            }

            StatusBarBrush(
                statusBarTop = statusBarTop,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}
