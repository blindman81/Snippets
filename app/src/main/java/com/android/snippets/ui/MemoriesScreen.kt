package com.android.snippets.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.android.snippets.logic.MemoryManager
import com.android.snippets.model.Photo
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.components.MemoryCarousel
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.MemoryViewModel
import java.util.Calendar
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MemoriesScreen(
    viewModel: MemoryViewModel = hiltViewModel(),
    bottomPadding: Dp = 0.dp
) {
    val memories = viewModel.historyMemories
    val scrollState = rememberScrollState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)
    var currentTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var transitioningCycleHour by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            val nextCycleMs = MemoryManager.getNextCycleStart(now)
            val waitMs = (nextCycleMs - now).coerceAtLeast(100L)
            delay(waitMs)
            val cycleHour = Calendar.getInstance().apply {
                timeInMillis = nextCycleMs
            }.get(Calendar.HOUR_OF_DAY)
            transitioningCycleHour = cycleHour
            delay(500L)
            viewModel.reconcileAtCycle(nextCycleMs)
            currentTimeMs = nextCycleMs
            delay(450L)
            transitioningCycleHour = null
        }
    }

    val (morningMemories, afternoonMemories, nightMemories) = remember(memories) {
        val cal = Calendar.getInstance()
        val morning = mutableListOf<Photo>()
        val afternoon = mutableListOf<Photo>()
        val night = mutableListOf<Photo>()
        for (photo in memories) {
            cal.timeInMillis = photo.surfacedTime
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            when (hour) {
                in MemoryManager.CYCLE_MORNING_HOUR until MemoryManager.CYCLE_AFTERNOON_HOUR -> morning.add(photo)
                in MemoryManager.CYCLE_AFTERNOON_HOUR until MemoryManager.CYCLE_EVENING_HOUR -> afternoon.add(photo)
                else -> night.add(photo)
            }
        }
        Triple(
            morning.sortedByDescending { it.surfacedTime }.take(MemoryManager.MEMORIES_PER_CYCLE),
            afternoon.sortedByDescending { it.surfacedTime }.take(MemoryManager.MEMORIES_PER_CYCLE),
            night.sortedByDescending { it.surfacedTime }.take(MemoryManager.MEMORIES_PER_CYCLE)
        )
    }

    val nextCycleSubtext = remember(currentTimeMs) {
        val nowCal = Calendar.getInstance().apply { timeInMillis = currentTimeMs }
        val nextCycleCal = Calendar.getInstance().apply {
            timeInMillis = MemoryManager.getNextCycleStart(nowCal.timeInMillis)
        }
        val timeLabel = when (nextCycleCal.get(Calendar.HOUR_OF_DAY)) {
            MemoryManager.CYCLE_MORNING_HOUR -> "9 AM"
            MemoryManager.CYCLE_AFTERNOON_HOUR -> "3 PM"
            else -> "9 PM"
        }
        val isToday = nowCal.get(Calendar.YEAR) == nextCycleCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == nextCycleCal.get(Calendar.DAY_OF_YEAR)
        val dayLabel = if (isToday) "today" else "tomorrow"
        "Next 5 at $timeLabel $dayLabel"
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            SmallFlexibleAppBar(
                title = "Memories",
                subtitle = if (memories.isEmpty()) null else nextCycleSubtext,
                subtitleFontWeight = FontWeight.Normal,
                scrollBehavior = scrollBehavior,
                scrollableState = scrollState
            )
        }
    ) { innerPadding ->
        if (memories.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding() + bottomPadding
                    ),
                contentAlignment = Alignment.Center
            ) {
                PremiumEmptyState(
                    icon = Icons.Outlined.AutoAwesome
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                    .padding(
                        top = innerPadding.calculateTopPadding() + 16.dp,
                        bottom = innerPadding.calculateBottomPadding() + bottomPadding + 24.dp,
                        start = 16.dp,
                        end = 16.dp
                    )
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp * 3 + 16.dp * 4)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Top),
                        horizontalAlignment = Alignment.Start
                    ) {
                        CycleCarouselSlot(
                            memories = morningMemories,
                            isTransitioning = transitioningCycleHour == MemoryManager.CYCLE_MORNING_HOUR,
                            emptyHour = "9",
                            emptyPeriod = "AM"
                        )

                        CycleCarouselSlot(
                            memories = afternoonMemories,
                            isTransitioning = transitioningCycleHour == MemoryManager.CYCLE_AFTERNOON_HOUR,
                            emptyHour = "3",
                            emptyPeriod = "PM"
                        )

                        CycleCarouselSlot(
                            memories = nightMemories,
                            isTransitioning = transitioningCycleHour == MemoryManager.CYCLE_EVENING_HOUR,
                            emptyHour = "9",
                            emptyPeriod = "PM"
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CycleCarouselSlot(
    memories: List<Photo>,
    isTransitioning: Boolean,
    emptyHour: String,
    emptyPeriod: String
) {
    val fadeSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedContent(
        targetState = isTransitioning,
        transitionSpec = {
            fadeIn(animationSpec = fadeSpec) togetherWith fadeOut(animationSpec = fadeSpec)
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp),
        label = "cycle_carousel_transition"
    ) { showingDots ->
        if (showingDots) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                ContainedLoadingIndicator(
                    modifier = Modifier.size(40.dp)
                )
            }
        } else if (memories.isNotEmpty()) {
            MemoryCarousel(memories = memories)
        } else {
            MemoryCarouselEmptyState(
                hour = emptyHour,
                period = emptyPeriod
            )
        }
    }
}
