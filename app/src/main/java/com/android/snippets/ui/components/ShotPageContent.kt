package com.android.snippets.ui.components

import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Size as CoilSize
import coil3.size.pxOrElse
import coil3.transform.Transformation
import com.android.snippets.model.Photo
import com.android.snippets.ui.shapes.CookieShape
import com.android.snippets.ui.util.BitmapBlurHelper
import com.android.snippets.ui.util.LocationUtils
import com.ln.android.snippets.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShotPageContent(
    photo: Photo,
    isCurrentPage: Boolean,
    isOpeningTransition: Boolean,
    uiAlpha: Float,
    progressProvider: () -> Float,
    wavePhaseProvider: () -> Float,
    rotationAngleProvider: () -> Float,
    shotColorScheme: ColorScheme,
    useDynamicColors: Boolean,
    onCookieClick: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    Box(modifier = Modifier.fillMaxSize()) {
        // Pre-blurred background photo (bypasses system "Reduce blur effects" accessibility setting)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer { clip = true }
        ) {
            val backdropRequest = remember(photo.uriString) {
                ImageRequest.Builder(context)
                    .data(photo.uriString)
                    .crossfade(false)
                    .allowHardware(false)
                    .transformations(BackdropBlurTransformation)
                    .build()
            }
            AsyncImage(
                model = backdropRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
            )
        }

        // Per-shot progress bar, star rating & metadata pills
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .graphicsLayer { alpha = uiAlpha }
        ) {
            ShotStoryProgressBar(
                progressProvider = { if (isCurrentPage) progressProvider() else 0f },
                wavePhaseProvider = { if (isCurrentPage) wavePhaseProvider() else 0f },
                color = shotColorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
                    .height(8.dp)
            )

            if (photo.rating > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 14.dp)
                        .size(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_star_rating),
                        contentDescription = null,
                        tint = shotColorScheme.surface,
                        modifier = Modifier.fillMaxSize()
                    )
                    Text(
                        text = photo.rating.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = shotColorScheme.onSurface,
                        modifier = Modifier.padding(top = 1.dp)
                    )
                }
            }

            ShotMetadataRow(
                photo = photo,
                shotColorScheme = shotColorScheme
            )
        }

        // Center 9-sided cookie & bottom snippets cloud
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(156.dp))

            Card(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onCookieClick()
                },
                shape = CookieShape,
                border = BorderStroke(4.dp, shotColorScheme.surface),
                colors = CardDefaults.cardColors(containerColor = shotColorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        rotationZ = if (isCurrentPage && !isOpeningTransition) rotationAngleProvider() else 0f
                    }
                    .clip(CookieShape)
            ) {
                val imageRequest = remember(photo.uriString) {
                    ImageRequest.Builder(context)
                        .data(photo.uriString)
                        .crossfade(false)
                        .allowHardware(false)
                        .memoryCacheKey(photo.uriString)
                        .build()
                }
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = if (isCurrentPage && !isOpeningTransition) -rotationAngleProvider() else 0f
                            scaleX = 1.25f
                            scaleY = 1.25f
                        }
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 48.dp, top = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                ) {
                    photo.snippets.forEach { snippet ->
                        FloatingSnippet(
                            text = snippet,
                            total = photo.snippets.size,
                            dynamicColors = useDynamicColors
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShotMetadataRow(
    photo: Photo,
    shotColorScheme: ColorScheme
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val dateString = remember(photo.id, photo.date, is24Hour) {
        val timeFormat = if (is24Hour) "HH:mm" else "h:mm a"
        SimpleDateFormat("EEE, d MMM • $timeFormat", Locale.getDefault()).format(Date(photo.date))
    }
    var locationText by remember(photo.id, photo.locationName, photo.locationLink) {
        mutableStateOf(LocationUtils.getLocationFromExif(context = null, photo = photo))
    }
    LaunchedEffect(photo.id, photo.locationName, photo.locationLink) {
        if (locationText.isNullOrBlank()) {
            val resolved = withContext(Dispatchers.IO) {
                LocationUtils.getLocationFromExif(context, photo)
            }
            if (!resolved.isNullOrBlank()) {
                locationText = resolved
            }
        }
    }
    val photoName = photo.name?.takeIf { it.isNotBlank() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (photoName != null) {
                MetadataPill(
                    text = photoName,
                    icon = Icons.AutoMirrored.Rounded.Label,
                    contentDescription = "Photo name",
                    pillKey = photo.id,
                    containerColor = shotColorScheme.surface,
                    contentColor = shotColorScheme.onSurface,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = shotColorScheme.surface,
            contentColor = shotColorScheme.onSurface,
            modifier = Modifier.height(24.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = "Date",
                    tint = shotColorScheme.onSurface,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = dateString.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = shotColorScheme.onSurface,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            val currentLoc = locationText
            if (!currentLoc.isNullOrBlank()) {
                MetadataPill(
                    text = currentLoc,
                    icon = Icons.Rounded.LocationOn,
                    contentDescription = "Location",
                    pillKey = photo.id,
                    containerColor = shotColorScheme.surface,
                    contentColor = shotColorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun MetadataPill(
    text: String,
    icon: ImageVector,
    contentDescription: String,
    pillKey: Any?,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.height(24.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(12.dp)
            )
            key(pillKey, text) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.basicMarquee(
                        iterations = Int.MAX_VALUE,
                        initialDelayMillis = 600
                    )
                )
            }
        }
    }
}

/**
 * Coil [Transformation] that pre-blurs the ShotScreen photo backdrop in software via
 * [BitmapBlurHelper] so it remains blurred even when the OS "Reduce blur effects"
 * accessibility setting suppresses GPU RenderEffect blurs.
 */
private object BackdropBlurTransformation : Transformation() {
    override val cacheKey: String = "com.android.snippets.ui.BackdropBlurTransformation"

    override suspend fun transform(input: Bitmap, size: CoilSize): Bitmap {
        val targetWidth = size.width.pxOrElse { input.width }.coerceAtLeast(1)
        val targetHeight = size.height.pxOrElse { input.height }.coerceAtLeast(1)
        return BitmapBlurHelper.createBlurredBackground(
            src = input,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            upscaleToTarget = false
        )
    }
}
