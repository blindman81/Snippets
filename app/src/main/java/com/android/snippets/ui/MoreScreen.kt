package com.android.snippets.ui

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.android.snippets.logic.BoxManager
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.LargeFlexibleAppBar
import com.android.snippets.ui.components.rememberCollapsedLargeFlexibleTopAppBarScrollBehavior
import com.android.snippets.ui.theme.ExpressiveGlyphSeeds
import com.android.snippets.ui.theme.rememberPastelGlyphColors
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
    onNavigateBack: () -> Unit,
    onAction: (String) -> Unit
) {
    val view = LocalView.current
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val scrollBehavior = rememberCollapsedLargeFlexibleTopAppBarScrollBehavior()

    val nextBoxName = remember(userBoxes) {
        BoxManager.generateNextBoxName(userBoxes)
    }

    val totalBoxesCount = remember(userBoxes) {
        BoxManager.computeOrderedBoxes(emptyList(), userBoxes).size
    }
    val boxesCountSubtext = if (totalBoxesCount == 1) "1 Box" else "$totalBoxesCount Boxes"

    val moreItems = remember(context, nextBoxName, boxesCountSubtext) {
        listOf(
            MoreItemData(
                label = "Create a Box",
                icon = R.drawable.ic_box,
                subtext = nextBoxName,
                seedColor = ExpressiveGlyphSeeds.SkyBlue,
                onClick = { onAction(MoreActivity.ACTION_CREATE_BOX) }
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
                icon = R.drawable.ic_leaderboard_outlined,
                subtext = "Insights, ratings, location",
                seedColor = ExpressiveGlyphSeeds.Orange,
                onClick = { context.startActivity(Intent(context, StatsActivity::class.java)) }
            ),
            MoreItemData(
                label = "Settings",
                icon = Icons.Outlined.Settings,
                subtext = "Theme, customization, backup",
                seedColor = ExpressiveGlyphSeeds.Gray,
                onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }
            ),
            MoreItemData(
                label = "About",
                icon = Icons.Outlined.Info,
                subtext = "Credits, licenses, contact mail",
                seedColor = ExpressiveGlyphSeeds.Gray,
                onClick = { context.startActivity(Intent(context, AboutActivity::class.java)) }
            )
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            LargeFlexibleAppBar(
                title = "More",
                onNavigationClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
                    onNavigateBack()
                },
                scrollBehavior = scrollBehavior,
                scrollableState = scrollState
            )
        }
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
    }
}
