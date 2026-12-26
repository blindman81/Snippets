package com.android.snippets.ui

import com.ln.android.snippets.R
import androidx.compose.ui.res.painterResource

import android.content.Intent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.android.snippets.data.repository.GroupStore
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringHorizontalOverscrollEffect
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GroupHistoryScreen() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val coroutineScope = rememberCoroutineScope()

    val tabs = remember { listOf("Joined", "Viewed") }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    val pagerOverscrollEffect = rememberSpringHorizontalOverscrollEffect(pagerState)

    var myGroups by remember(context) { mutableStateOf(GroupStore.loadGroups(context)) }
    var joinedHistory by remember(context) { mutableStateOf(GroupStore.loadJoinedHistory(context)) }
    var viewedHistory by remember(context) { mutableStateOf(GroupStore.loadViewedHistory(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                myGroups = GroupStore.loadGroups(context)
                joinedHistory = GroupStore.loadJoinedHistory(context)
                viewedHistory = GroupStore.loadViewedHistory(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val uniformSmallSize = IconButtonDefaults.smallContainerSize(
        IconButtonDefaults.IconButtonWidthOption.Uniform
    )

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            Column {
                SmallFlexibleAppBar(
                    title = "Group history",
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    navigationIcon = R.drawable.ic_arrow_back,
                    navigationContentDescription = "Back",
                    onNavigationClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        backDispatcher?.onBackPressed()
                            ?: (context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
                            ?: (context as? ComponentActivity)?.finish()
                    },
                    scrollBehavior = scrollBehavior
                )

                SecondaryTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    tabs.forEachIndexed { index, tabTitle ->
                        val isSelected = pagerState.currentPage == index
                        Tab(
                            selected = isSelected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(index)
                                }
                            },
                            modifier = Modifier.clip(
                                RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = 4.dp,
                                    bottomEnd = 4.dp
                                )
                            ),
                            text = {
                                Text(
                                    text = tabTitle,
                                    fontFamily = LocalAppFontFamily.current,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        )
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            overscrollEffect = pagerOverscrollEffect,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val pageScrollState = rememberScrollState()
            val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect(pageScrollState)
            val activeGroups = if (page == 0) {
                joinedHistory
            } else {
                val joinedIds = myGroups.map { it.id }.toSet()
                viewedHistory.filterNot { it.id in joinedIds }
            }

            if (activeGroups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(pageScrollState, overscrollEffect = pageOverscrollEffect)
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    PremiumEmptyState(icon = R.drawable.ic_history)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(pageScrollState, overscrollEffect = pageOverscrollEffect)
                        .adaptiveContentWidth()
                        .padding(
                            top = innerPadding.calculateTopPadding() + 16.dp,
                            bottom = innerPadding.calculateBottomPadding() + 24.dp,
                            start = 16.dp,
                            end = 16.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    activeGroups.forEachIndexed { index, group ->
                        val isJoined = myGroups.any { it.id == group.id }
                        val groupLeading: (@Composable () -> Unit)? = if (group.photoUri.isNotBlank()) {
                            {
                                AsyncImage(
                                    model = group.photoUri,
                                    contentDescription = group.name,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        } else {
                            null
                        }

                        val openGroup: () -> Unit = {
                            val intent = Intent(context, GroupActivity::class.java).apply {
                                putExtra(GroupActivity.EXTRA_GROUP_ID, group.id)
                                putExtra(GroupActivity.EXTRA_GROUP_NAME, group.name)
                                putExtra(GroupActivity.EXTRA_GROUP_REGION, group.regionId)
                                putExtra(GroupActivity.EXTRA_GROUP_IS_PUBLIC, group.isPublic)
                            }
                            context.startActivity(intent)
                        }

                        if (page == 0) {
                            ExpressiveSegmentedListItem(
                                index = index,
                                count = activeGroups.size,
                                label = group.name,
                                subtext = group.regionId.ifBlank { if (group.isPublic) "Public" else "Private" },
                                icon = R.drawable.ic_group,
                                leadingContent = groupLeading,
                                trailingContent = {
                                    FilledIconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                            openGroup()
                                        },
                                        shapes = IconButtonDefaults.shapes(),
                                        modifier = Modifier.size(uniformSmallSize)
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_check),
                                                contentDescription = "Joined ${group.name}",
                                                modifier = Modifier.size(IconButtonDefaults.smallIconSize)
                                            )
                                        }
                                    }
                                },
                                onClick = openGroup
                            )
                        } else {
                            ExpressiveSegmentedListItem(
                                index = index,
                                count = activeGroups.size,
                                label = group.name,
                                subtext = group.regionId.ifBlank { if (group.isPublic) "Public" else "Private" },
                                icon = R.drawable.ic_group,
                                leadingContent = groupLeading,
                                onClick = openGroup
                            )
                        }
                    }
                }
            }
        }
    }
}
