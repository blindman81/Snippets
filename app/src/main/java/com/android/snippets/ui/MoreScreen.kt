package com.android.snippets.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.snippets.logic.BoxManager
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.StatusBarBrush
import com.android.snippets.ui.theme.ExpressiveGlyphSeeds
import com.android.snippets.ui.theme.rememberPastelGlyphColors
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.ln.android.snippets.R

private data class MoreItemData(
    val label: String,
    val icon: Any,
    val subtext: String? = null,
    val seedColor: Color,
    val onClick: () -> Unit
)

@Composable
fun MoreScreen(
    userBoxes: List<String> = emptyList(),
    bottomPadding: Dp = 0.dp,
    onCreateBox: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)

    val nextBoxName = remember(userBoxes) {
        BoxManager.generateNextBoxName(userBoxes)
    }

    val totalBoxesCount = remember(userBoxes) {
        BoxManager.computeOrderedBoxes(emptyList(), userBoxes).size
    }
    val boxesCountSubtext = if (totalBoxesCount == 1) "1 box" else "$totalBoxesCount boxes"

    val moreItems = remember(context, nextBoxName, boxesCountSubtext, onCreateBox) {
        listOf(
            MoreItemData(
                label = "Add box",
                icon = R.drawable.ic_box_add_filled,
                subtext = nextBoxName,
                seedColor = ExpressiveGlyphSeeds.SkyBlue,
                onClick = onCreateBox
            ),
            MoreItemData(
                label = "Reorder",
                icon = R.drawable.ic_reorder,
                subtext = boxesCountSubtext,
                seedColor = ExpressiveGlyphSeeds.SkyBlue,
                onClick = { context.startActivity(Intent(context, ReorderBoxesActivity::class.java)) }
            ),
            MoreItemData(
                label = "Stats",
                icon = Icons.Rounded.QueryStats,
                subtext = "Insights, ratings, location",
                seedColor = ExpressiveGlyphSeeds.Orange,
                onClick = { context.startActivity(Intent(context, StatsActivity::class.java)) }
            ),
            MoreItemData(
                label = "Settings",
                icon = Icons.Rounded.Settings,
                subtext = "Theme, customization, backup",
                seedColor = ExpressiveGlyphSeeds.Gray,
                onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }
            ),
            MoreItemData(
                label = "About",
                icon = Icons.Rounded.Info,
                subtext = "Credits, licenses, contact mail",
                seedColor = ExpressiveGlyphSeeds.Gray,
                onClick = { context.startActivity(Intent(context, AboutActivity::class.java)) }
            )
        )
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                    .heightIn(min = maxHeight + 1.dp)
                    .padding(
                        top = statusBarTop + 16.dp,
                        bottom = innerPadding.calculateBottomPadding() + bottomPadding + 24.dp,
                        start = 16.dp,
                        end = 16.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                moreItems.forEachIndexed { index, item ->
                    val glyphColors = rememberPastelGlyphColors(seedColor = item.seedColor)
                    ExpressiveSegmentedListItem(
                        index = index,
                        count = moreItems.size,
                        label = item.label,
                        subtext = item.subtext,
                        icon = item.icon,
                        iconContainerColor = glyphColors.container,
                        iconColor = glyphColors.glyph,
                        onClick = item.onClick
                    )
                }
            }

            StatusBarBrush(
                statusBarTop = statusBarTop,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}
