package com.android.snippets.ui.components

import com.ln.android.snippets.R
import androidx.compose.ui.res.painterResource

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import com.android.snippets.model.Photo
import com.android.snippets.ui.ShotActivity
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringHorizontalOverscrollEffect
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect

internal object ShotPlaybackPrefs {
    private const val PREFS_NAME = "shot_playback_prefs"

    private fun key(playlistKey: String): String = "last_shot_$playlistKey"

    fun getLastShotId(context: Context, playlistKey: String): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key(playlistKey), null)
    }

    fun setLastShotId(context: Context, playlistKey: String, photoId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key(playlistKey), photoId)
            .apply()
    }

    fun clearLastShotId(context: Context, playlistKey: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(key(playlistKey))
            .apply()
    }
}

private fun showPlayingShotsToast(context: Context, remainingCount: Int) {
    val count = remainingCount.coerceAtLeast(1)
    val toastText = if (count == 1) "Playing 1 Shot" else "Playing $count Shots"
    Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
}

@Composable
fun ShotCarouselsContainer(
    monthlyGroups: List<Pair<String, List<Photo>>>,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    likeCounts: Map<String, Int>? = null,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(listState)
    LazyColumn(
        state = listState,
        overscrollEffect = overscrollEffect,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(
            items = monthlyGroups,
            key = { (monthLabel, _) -> "month_$monthLabel" }
        ) { (monthLabel, monthShots) ->
            ShotCarouselSection(
                title = monthLabel,
                shots = monthShots,
                likeCounts = likeCounts,
                modifier = Modifier.adaptiveContentWidth(maxWidth = 1120.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ShotCarouselSection(
    title: String,
    shots: List<Photo>,
    likeCounts: Map<String, Int>? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = LocalAppFontFamily.current,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )

            val buttonSize = ButtonDefaults.MinHeight
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    val lastShotId = ShotPlaybackPrefs.getLastShotId(context, title)
                    val startIndex = lastShotId
                        ?.let { id -> shots.indexOfFirst { it.id == id } }
                        ?.takeIf { it >= 0 }
                        ?: shots.indexOfFirst { !it.isViewed }.takeIf { it >= 0 }
                        ?: 0
                    val remainingCount = (shots.size - startIndex).coerceAtLeast(1)
                    showPlayingShotsToast(context, remainingCount)
                    val intent = Intent(context, ShotActivity::class.java).apply {
                        putStringArrayListExtra("shot_ids", ArrayList(shots.map { it.id }))
                        putExtra("shot_index", startIndex)
                        putExtra("playlist_key", title)
                    }
                    context.startActivity(intent)
                },
                shapes = ButtonDefaults.shapes(),
                contentPadding = ButtonDefaults.contentPaddingFor(buttonSize),
                modifier = Modifier.height(buttonSize)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_play_arrow),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.iconSizeFor(buttonSize))
                )
                Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                Text(
                    text = "Play",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = LocalAppFontFamily.current,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        ShotCarousel(
            shots = shots,
            playlistKey = title,
            likeCounts = likeCounts,
            modifier = Modifier
                .fillMaxWidth()
                .height(205.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShotCarousel(
    shots: List<Photo>,
    modifier: Modifier = Modifier,
    playlistKey: String? = null,
    likeCounts: Map<String, Int>? = null
) {
    val carouselState = rememberCarouselState { shots.size }
    val carouselOverscrollEffect = rememberSpringHorizontalOverscrollEffect(carouselState)
    val carouselOverscrollFactory = remember(carouselOverscrollEffect) {
        CarouselOverscrollFactory(carouselOverscrollEffect)
    }
    val cardShape = RoundedCornerShape(28.dp)
    val allShotIds = remember(shots) { shots.map { it.id } }

    CompositionLocalProvider(LocalOverscrollFactory provides carouselOverscrollFactory) {
        HorizontalMultiBrowseCarousel(
            state = carouselState,
            preferredItemWidth = 186.dp,
            itemSpacing = 8.dp,
            minSmallItemWidth = CarouselDefaults.MaxSmallItemSize,
            maxSmallItemWidth = CarouselDefaults.MaxSmallItemSize,
            flingBehavior = CarouselDefaults.noSnapFlingBehavior(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = modifier
                .fillMaxWidth()
                .fillMaxHeight()
        ) { index ->
            val photo = shots[index]

            ShotCarouselCard(
                photo = photo,
                index = index,
                allShotIds = allShotIds,
                playlistKey = playlistKey,
                likeCount = likeCounts?.get(photo.id) ?: if (likeCounts != null) 0 else null,
                modifier = Modifier
                    .fillMaxSize()
                    .maskClip(cardShape)
            )
        }
    }
}

private data class CarouselOverscrollFactory(
    private val overscrollEffect: OverscrollEffect
) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = overscrollEffect
}

@Composable
private fun ShotCarouselCard(
    photo: Photo,
    index: Int,
    allShotIds: List<String>,
    playlistKey: String? = null,
    likeCount: Int? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val photoName = remember(photo.name) {
        photo.name?.trim()?.takeIf { it.isNotEmpty() }
    }

    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    showPlayingShotsToast(context, allShotIds.size - index)
                    val intent = Intent(context, ShotActivity::class.java).apply {
                        putStringArrayListExtra("shot_ids", ArrayList(allShotIds))
                        putExtra("shot_index", index)
                        putExtra("photo_id", photo.id)
                        if (playlistKey != null) {
                            putExtra("playlist_key", playlistKey)
                        }
                    }
                    context.startActivity(intent)
                }
            )
    ) {
        val imageRequest = remember(photo.uriString) {
            val cardCacheKey = "${photo.uriString}_card"
            ImageRequest.Builder(context)
                .data(photo.uriString)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .memoryCacheKey(cardCacheKey)
                .placeholderMemoryCacheKey(cardCacheKey)
                .build()
        }

        AsyncImage(
            model = imageRequest,
            contentDescription = photoName ?: "Shot ${index + 1}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (likeCount != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_favorite_filled),
                        contentDescription = "Favorites",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = likeCount.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = LocalAppFontFamily.current,
                        color = Color.White
                    )
                }
            }
        }
    }
}
