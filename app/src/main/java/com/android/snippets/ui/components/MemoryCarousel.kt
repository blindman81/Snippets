package com.android.snippets.ui.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselItemDrawInfo
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.android.snippets.model.Photo
import com.android.snippets.ui.MemoryActivity
import com.android.snippets.ui.theme.GoogleSansExtraExpanded
import com.android.snippets.ui.theme.GoogleSansExtraExpandedSlanted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MemoryCarousel(
    memories: List<Photo>,
    modifier: Modifier = Modifier
) {
    val carouselState = rememberCarouselState { memories.size }
    val coroutineScope = rememberCoroutineScope()
    val cardShape = MaterialTheme.shapes.extraLarge
    val scrollAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    HorizontalMultiBrowseCarousel(
        state = carouselState,
        preferredItemWidth = 280.dp,
        itemSpacing = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(240.dp)
    ) { index ->
        val photo = memories[index]

        MemoryCarouselCard(
            photo = photo,
            index = index,
            carouselItemDrawInfo = carouselItemDrawInfo,
            onScrollToItem = {
                coroutineScope.launch {
                    carouselState.animateScrollToItem(
                        item = index,
                        animationSpec = scrollAnimationSpec
                    )
                }
            },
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
    carouselItemDrawInfo: CarouselItemDrawInfo,
    onScrollToItem: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val photoName = remember(photo.name) {
        photo.name?.trim()?.takeIf { it.isNotEmpty() }
    }

    val itemExpansionFraction by remember(carouselItemDrawInfo) {
        derivedStateOf {
            val range = carouselItemDrawInfo.maxSize - carouselItemDrawInfo.minSize
            if (range <= 0f) {
                1f
            } else {
                ((carouselItemDrawInfo.size - carouselItemDrawInfo.minSize) / range).coerceIn(0f, 1f)
            }
        }
    }

    val heroContentAlpha by remember(carouselItemDrawInfo) {
        derivedStateOf {
            ((itemExpansionFraction - 0.6f) / 0.35f).coerceIn(0f, 1f)
        }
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
                    if (itemExpansionFraction < 0.85f) {
                        onScrollToItem()
                    } else {
                        val intent = Intent(context, MemoryActivity::class.java).apply {
                            putExtra("memory_index", index)
                            putExtra("photo_id", photo.id)
                        }
                        context.startActivity(intent)
                    }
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = heroContentAlpha }
        ) {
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
                    fontSize = 20.sp,
                    lineHeight = 22.sp,
                    letterSpacing = 1.5.sp,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = dayLabel,
                    color = Color.White,
                    fontFamily = GoogleSansExtraExpandedSlanted,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 44.sp,
                    lineHeight = 46.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            if (photoName != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(64.dp)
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
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }
        }
    }
}
