@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.android.snippets.ui

import androidx.compose.ui.res.painterResource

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.android.snippets.logic.BoxManager
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.SectionHeader
import com.android.snippets.ui.components.StatusBarBrush
import com.android.snippets.ui.components.statusBarBlur
import com.android.snippets.ui.shapes.CookieIconSurface
import com.android.snippets.ui.shapes.cookieShape
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.ln.android.snippets.R

private data class MoreItemData(
    val label: String,
    val icon: Any,
    val subtext: String? = null,
    val leadingContent: (@Composable () -> Unit)? = null,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MoreScreen(
    userBoxes: List<String> = emptyList(),
    profileName: String = "",
    profilePhotoUri: String = "",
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
        1 + BoxManager.computeOrderedBoxes(emptyList(), userBoxes).size
    }
    val boxesCountSubtext = if (totalBoxesCount == 1) "1 box" else "$totalBoxesCount boxes"
    val trimmedProfileName = remember(profileName) { profileName.trim() }

    val moreSections = remember(
        context,
        nextBoxName,
        boxesCountSubtext,
        onCreateBox,
        trimmedProfileName,
        profilePhotoUri
    ) {
        val profileLabel = trimmedProfileName.ifBlank { "Profile" }
        val profileSubtext = if (trimmedProfileName.isNotBlank()) "Profile" else "Set profile picture and name"
        val profileLeadingContent: @Composable () -> Unit = if (profilePhotoUri.isNotBlank()) {
            {
                AsyncImage(
                    model = profilePhotoUri,
                    contentDescription = profileLabel,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(cookieShape()),
                    contentScale = ContentScale.Crop
                )
            }
        } else {
            {
                CookieIconSurface(size = 44.dp) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_person_outlined),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        listOf(
            "You" to listOf(
                MoreItemData(
                    label = profileLabel,
                    icon = R.drawable.ic_person_outlined,
                    subtext = profileSubtext,
                    leadingContent = profileLeadingContent,
                    onClick = { context.startActivity(Intent(context, ProfileActivity::class.java)) }
                ),
                MoreItemData(
                    label = "Stats",
                    icon = R.drawable.ic_query_stats,
                    subtext = "Insights, ratings, location",
                    onClick = { context.startActivity(Intent(context, StatsActivity::class.java)) }
                )
            ),
            "Box" to listOf(
                MoreItemData(
                    label = "Add box",
                    icon = R.drawable.ic_box_add,
                    subtext = nextBoxName,
                    onClick = onCreateBox
                ),
                MoreItemData(
                    label = "Reorder",
                    icon = R.drawable.ic_reorder,
                    subtext = boxesCountSubtext,
                    onClick = { context.startActivity(Intent(context, ReorderBoxesActivity::class.java)) }
                )
            ),
            "App" to listOf(
                MoreItemData(
                    label = "Settings",
                    icon = R.drawable.ic_settings,
                    subtext = "Theme, customization, backup",
                    onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }
                ),
                MoreItemData(
                    label = "Tips",
                    icon = R.drawable.ic_lightbulb,
                    subtext = "Tap shortcuts, long press",
                    onClick = { context.startActivity(Intent(context, TipsActivity::class.java)) }
                ),
                MoreItemData(
                    label = "About",
                    icon = R.drawable.ic_info,
                    subtext = "Credits, licenses, contact mail",
                    onClick = { context.startActivity(Intent(context, AboutActivity::class.java)) }
                )
            )
        )
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarBlur(statusBarTop = statusBarTop)
                    .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                    .heightIn(min = maxHeight + 1.dp)
                    .adaptiveContentWidth()
                    .padding(
                        top = statusBarTop + 16.dp,
                        bottom = innerPadding.calculateBottomPadding() + bottomPadding + 24.dp,
                        start = 16.dp,
                        end = 16.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                moreSections.forEach { (sectionTitle, sectionItems) ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SectionHeader(
                            title = sectionTitle,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        sectionItems.forEachIndexed { index, item ->
                            ExpressiveSegmentedListItem(
                                index = index,
                                count = sectionItems.size,
                                label = item.label,
                                subtext = item.subtext,
                                icon = item.icon,
                                leadingContent = item.leadingContent,
                                onClick = item.onClick
                            )
                        }
                    }
                }
            }

            StatusBarBrush(
                statusBarTop = statusBarTop,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}
