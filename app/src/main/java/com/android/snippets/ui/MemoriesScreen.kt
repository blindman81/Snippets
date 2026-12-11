package com.android.snippets.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import com.android.snippets.ui.components.MemoryCarouselsContainer
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.viewmodel.MemoryViewModel
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoriesScreen(
    viewModel: MemoryViewModel = hiltViewModel(),
    bottomPadding: Dp = 0.dp
) {
    val memories = viewModel.historyMemories
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var currentTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var transitioningCycleHour by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            val nextCycleMs = MemoryManager.getNextCycleStart(now)
            val preCycleMs = nextCycleMs - TimeUnit.MINUTES.toMillis(5)
            val cycleHour = Calendar.getInstance().apply {
                timeInMillis = nextCycleMs
            }.get(Calendar.HOUR_OF_DAY)

            if (System.currentTimeMillis() < preCycleMs) {
                while (System.currentTimeMillis() < preCycleMs) {
                    delay((preCycleMs - System.currentTimeMillis()).coerceAtLeast(1L))
                }
                currentTimeMs = System.currentTimeMillis()
            }

            while (System.currentTimeMillis() < nextCycleMs) {
                delay((nextCycleMs - System.currentTimeMillis()).coerceAtLeast(1L))
            }

            transitioningCycleHour = cycleHour
            delay(500L)
            viewModel.reconcileAtCycle(nextCycleMs)
            currentTimeMs = nextCycleMs
            delay(450L)
            transitioningCycleHour = null
        }
    }

    val hiddenCycleHour = remember(currentTimeMs) {
        val nextCycleAtClock = MemoryManager.getNextCycleStart(currentTimeMs)
        if (nextCycleAtClock - currentTimeMs in 1L..TimeUnit.MINUTES.toMillis(5)) {
            Calendar.getInstance().apply { timeInMillis = nextCycleAtClock }.get(Calendar.HOUR_OF_DAY)
        } else {
            null
        }
    }

    val (nineAmMemories, threePmMemories, ninePmMemories) = remember(memories) {
        val cal = Calendar.getInstance()
        val nineAm = mutableListOf<Photo>()
        val threePm = mutableListOf<Photo>()
        val ninePm = mutableListOf<Photo>()
        for (photo in memories) {
            cal.timeInMillis = photo.surfacedTime
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            when (hour) {
                in MemoryManager.CYCLE_MORNING_HOUR until MemoryManager.CYCLE_AFTERNOON_HOUR -> nineAm.add(photo)
                in MemoryManager.CYCLE_AFTERNOON_HOUR until MemoryManager.CYCLE_EVENING_HOUR -> threePm.add(photo)
                else -> ninePm.add(photo)
            }
        }
        Triple(
            nineAm.sortedByDescending { it.surfacedTime }.take(MemoryManager.MEMORIES_PER_CYCLE),
            threePm.sortedByDescending { it.surfacedTime }.take(MemoryManager.MEMORIES_PER_CYCLE),
            ninePm.sortedByDescending { it.surfacedTime }.take(MemoryManager.MEMORIES_PER_CYCLE)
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
                scrollBehavior = scrollBehavior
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding() + 16.dp,
                        bottom = innerPadding.calculateBottomPadding() + bottomPadding + 16.dp,
                        start = 16.dp,
                        end = 16.dp
                    )
            ) {
                MemoryCarouselsContainer(
                    nineAmMemories = nineAmMemories,
                    threePmMemories = threePmMemories,
                    ninePmMemories = ninePmMemories,
                    hiddenCycleHour = hiddenCycleHour,
                    transitioningCycleHour = transitioningCycleHour
                )
            }
        }
    }
}
