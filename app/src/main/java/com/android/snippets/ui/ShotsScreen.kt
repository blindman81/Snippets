package com.android.snippets.ui

import com.ln.android.snippets.R

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import com.android.snippets.logic.PhotoSearchHelper
import com.android.snippets.ui.components.ShotCarouselsContainer
import com.android.snippets.ui.components.StatusBarBrush
import com.android.snippets.ui.components.statusBarBlur
import com.android.snippets.viewmodel.ShotsViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShotsScreen(
    viewModel: ShotsViewModel = hiltViewModel(),
    bottomPadding: Dp = 0.dp
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val boxGroups = remember(
        viewModel.photos,
        viewModel.userBoxes,
        viewModel.boxIcons,
        viewModel.boxNames,
        viewModel.boxOrder
    ) {
        val orderedKeys = listOf("Home") + BoxManager.computeOrderedBoxes(viewModel.boxOrder, viewModel.userBoxes)
        val sortedShots = viewModel.liveShots.sortedByDescending { it.date }
        orderedKeys.mapNotNull { boxKey ->
            val matchingShots = if (boxKey == "Home" || boxKey == "Box") {
                sortedShots
            } else {
                sortedShots.filter { photo ->
                    PhotoSearchHelper.matchesTab(photo, boxKey, viewModel.boxIcons)
                }
            }
            if (matchingShots.isEmpty()) {
                null
            } else {
                val boxId = BoxManager.getBoxId(
                    box = boxKey,
                    userBoxes = viewModel.userBoxes,
                    boxIcons = viewModel.boxIcons,
                    boxNames = viewModel.boxNames
                )
                boxId to matchingShots
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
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
                        icon = R.drawable.ic_add_photo_alternate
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
