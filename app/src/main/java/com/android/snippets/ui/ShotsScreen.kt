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
import com.android.snippets.ui.components.ShotCarouselsContainer
import com.android.snippets.ui.components.StatusBarBrush
import com.android.snippets.ui.components.statusBarBlur
import com.android.snippets.viewmodel.ShotsViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ShotsScreen(
    viewModel: ShotsViewModel = hiltViewModel(),
    bottomPadding: Dp = 0.dp
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val monthlyGroups = remember(viewModel.photos) {
        val cal = Calendar.getInstance()
        val labelFormat = SimpleDateFormat("MMM, yyyy", Locale.getDefault())
        viewModel.photos
            .filter { !it.name.isNullOrBlank() && it.snippets.isNotEmpty() }
            .sortedByDescending { it.date }
            .groupBy { photo ->
                cal.timeInMillis = photo.date
                val year = cal.get(Calendar.YEAR)
                val month = cal.get(Calendar.MONTH)
                (year * 12 + month) to labelFormat.format(Date(photo.date))
            }
            .entries
            .sortedByDescending { it.key.first }
            .map { it.key.second to it.value }
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            if (monthlyGroups.isEmpty()) {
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
                    monthlyGroups = monthlyGroups,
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
