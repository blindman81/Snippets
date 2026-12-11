package com.android.snippets.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.android.snippets.logic.MemoryManager
import com.android.snippets.model.Photo
import com.android.snippets.ui.MemoryActivity
import com.android.snippets.ui.MemoryCarouselEmptyState
import com.android.snippets.ui.theme.GoogleSansExtraExpanded
import com.android.snippets.ui.theme.GoogleSansExtraExpandedSlanted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryCarouselsContainer(
    nineAmMemories: List<Photo>,
    threePmMemories: List<Photo>,
    ninePmMemories: List<Photo>,
    hiddenCycleHour: Int?,
    transitioningCycleHour: Int?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Top),
        horizontalAlignment = Alignment.Start
    ) {
        // 9 AM container and carousel
        CycleCarouselContainer(
            memories = if (hiddenCycleHour == MemoryManager.CYCLE_MORNING_HOUR) emptyList() else nineAmMemories,
            isTransitioning = transitioningCycleHour == MemoryManager.CYCLE_MORNING_HOUR,
            emptyHour = "9",
            emptyPeriod = "AM",
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )

        // 3 PM container and carousel
        CycleCarouselContainer(
            memories = if (hiddenCycleHour == MemoryManager.CYCLE_AFTERNOON_HOUR) emptyList() else threePmMemories,
            isTransitioning = transitioningCycleHour == MemoryManager.CYCLE_AFTERNOON_HOUR,
            emptyHour = "3",
            emptyPeriod = "PM",
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )

        // 9 PM container and carousel
        CycleCarouselContainer(
            memories = if (hiddenCycleHour == MemoryManager.CYCLE_EVENING_HOUR) emptyList() else ninePmMemories,
            isTransitioning = transitioningCycleHour == MemoryManager.CYCLE_EVENING_HOUR,
            emptyHour = "9",
            emptyPeriod = "PM",
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

@Composable
private fun CycleCarouselContainer(
    memories: List<Photo>,
    isTransitioning: Boolean,
    emptyHour: String,
    emptyPeriod: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier
    ) {
        CycleCarouselSlot(
            memories = memories,
            isTransitioning = isTransitioning,
            emptyHour = emptyHour,
            emptyPeriod = emptyPeriod,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 8.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CycleCarouselSlot(
    memories: List<Photo>,
    isTransitioning: Boolean,
    emptyHour: String,
    emptyPeriod: String,
    modifier: Modifier = Modifier
) {
    val fadeSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedContent(
        targetState = isTransitioning,
        transitionSpec = {
            fadeIn(animationSpec = fadeSpec) togetherWith fadeOut(animationSpec = fadeSpec)
        },
        modifier = modifier,
        label = "cycle_carousel_transition"
    ) { showingIndicator ->
        if (showingIndicator) {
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MemoryCarousel(
    memories: List<Photo>,
    modifier: Modifier = Modifier
) {
    val carouselState = rememberCarouselState { memories.size }
    val cardShape = MaterialTheme.shapes.large

    HorizontalUncontainedCarousel(
        state = carouselState,
        itemWidth = 172.dp,
        itemSpacing = 8.dp,
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
    ) { index ->
        val photo = memories[index]

        MemoryCarouselCard(
            photo = photo,
            index = index,
            modifier = Modifier
                .fillMaxSize()
                .maskClip(cardShape)
        )
    }
}

@Composable
private fun MemoryCarouselCard(
    photo: Photo,
    index: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val photoName = remember(photo.name) {
        photo.name?.trim()?.takeIf { it.isNotEmpty() }
    }

    val (monthLabel, dayLabel) = remember(photo.id, photo.date) {
        val date = Date(photo.date)
        val locale = Locale.getDefault()
        val month = SimpleDateFormat("MMM", locale).format(date).uppercase(locale)
        val day = SimpleDateFormat("d", locale).format(date)
        month to day
    }

    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    val intent = Intent(context, MemoryActivity::class.java).apply {
                        putExtra("memory_index", index)
                        putExtra("photo_id", photo.id)
                    }
                    context.startActivity(intent)
                }
            )
    ) {
        val imageRequest = remember(photo.uriString) {
            ImageRequest.Builder(context)
                .data(photo.uriString)
                .crossfade(true)
                .build()
        }

        AsyncImage(
            model = imageRequest,
            contentDescription = photoName ?: "Memory ${index + 1}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.25f))
        )

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy((-2).dp)
        ) {
            Text(
                text = monthLabel,
                color = Color.White.copy(alpha = 0.9f),
                fontFamily = GoogleSansExtraExpandedSlanted,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                lineHeight = 17.sp,
                letterSpacing = 1.2.sp,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = dayLabel,
                color = Color.White,
                fontFamily = GoogleSansExtraExpandedSlanted,
                fontWeight = FontWeight.SemiBold,
                fontSize = 32.sp,
                lineHeight = 34.sp,
                maxLines = 1,
                softWrap = false
            )
        }

        if (photoName != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.65f)
                            )
                        )
                    )
            )

            Text(
                text = photoName,
                color = Color.White,
                fontFamily = GoogleSansExtraExpanded,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}
