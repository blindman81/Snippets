package com.android.snippets.ui.components

import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.StarHalf
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CopyAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Size as CoilSize
import coil3.size.pxOrElse
import coil3.transform.Transformation
import com.android.snippets.model.Photo
import com.android.snippets.ui.shapes.cookieShape
import com.android.snippets.ui.theme.GoogleSansFlexRound
import com.android.snippets.ui.util.BitmapBlurHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShotPageContent(
    photo: Photo,
    isCurrentPage: Boolean,
    isOpeningTransition: Boolean,
    uiAlpha: Float,
    progressProvider: () -> Float,
    rotationAngleProvider: () -> Float,
    shotColorScheme: ColorScheme,
    useDynamicColors: Boolean,
    profileName: String = "",
    profilePhotoUri: String = "",
    isFavorited: Boolean = false,
    onFavoriteClick: () -> Unit = {},
    onCopyAllClick: () -> Unit = {},
    onShareClick: () -> Unit = {},
    onCookieClick: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    Box(modifier = Modifier.fillMaxSize()) {
        // Pre-blurred background photo
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer { clip = true }
        ) {
            val backdropRequest = remember(photo.uriString) {
                val metrics = context.resources.displayMetrics
                val blurW = (metrics.widthPixels * 0.15f).toInt().coerceAtLeast(16)
                val blurH = (metrics.heightPixels * 0.15f).toInt().coerceAtLeast(16)
                ImageRequest.Builder(context)
                    .data(photo.uriString)
                    .size(blurW, blurH)
                    .precision(Precision.INEXACT)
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
            LinearWavyProgressIndicator(
                progress = { if (isCurrentPage) progressProvider() else 0f },
                color = shotColorScheme.surface,
                trackColor = shotColorScheme.surface.copy(alpha = 0.35f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            )

            ShotMetadataStack(
                photo = photo,
                shotColorScheme = shotColorScheme,
                profileName = profileName,
                profilePhotoUri = profilePhotoUri
            )
        }

        // Center 9-sided cookie positioned in exact center middle
        // Center 9-sided cookie positioned in exact vertical middle
        val shape = cookieShape()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Card(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onCookieClick()
                },
                shape = shape,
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
                    .clip(shape)
            ) {
                val imageRequest = remember(photo.uriString) {
                    ImageRequest.Builder(context)
                        .data(photo.uriString)
                        .precision(Precision.INEXACT)
                        .crossfade(false)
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
        }

        // Bottom snippets cloud + optional public action buttons
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .systemBarsPadding()
                .padding(bottom = 28.dp, top = 16.dp)
                .graphicsLayer { alpha = uiAlpha },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                photo.snippets.forEach { snippet ->
                    FloatingSnippet(
                        text = snippet,
                        total = photo.snippets.size,
                        dynamicColors = useDynamicColors,
                        sizeScale = 0.78f
                    )
                }
            }

            if (photo.isPublic) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val buttonSize = IconButtonDefaults.smallContainerSize()
                    val iconSize = IconButtonDefaults.smallIconSize
                    val shapes = IconButtonDefaults.shapes()
                    val outlineBorder = BorderStroke(1.dp, shotColorScheme.surface)

                    OutlinedIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onFavoriteClick()
                        },
                        shapes = shapes,
                        border = outlineBorder,
                        colors = IconButtonDefaults.outlinedIconButtonColors(
                            containerColor = if (isFavorited) shotColorScheme.surface else Color.Transparent,
                            contentColor = if (isFavorited) shotColorScheme.primary else shotColorScheme.surface
                        ),
                        modifier = Modifier.size(buttonSize)
                    ) {
                        Icon(
                            imageVector = if (isFavorited) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            modifier = Modifier.size(iconSize)
                        )
                    }

                    OutlinedIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onCopyAllClick()
                        },
                        shapes = shapes,
                        border = outlineBorder,
                        colors = IconButtonDefaults.outlinedIconButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = shotColorScheme.surface
                        ),
                        modifier = Modifier.size(buttonSize)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CopyAll,
                            contentDescription = "Copy all",
                            modifier = Modifier.size(iconSize)
                        )
                    }

                    OutlinedIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onShareClick()
                        },
                        shapes = shapes,
                        border = outlineBorder,
                        colors = IconButtonDefaults.outlinedIconButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = shotColorScheme.surface
                        ),
                        modifier = Modifier.size(buttonSize)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share",
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShotMetadataStack(
    photo: Photo,
    shotColorScheme: ColorScheme,
    profileName: String,
    profilePhotoUri: String
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val dateString = remember(photo.id, photo.date, is24Hour) {
        val timeFormat = if (is24Hour) "HH:mm" else "h:mm a"
        SimpleDateFormat("EEE, d MMM, $timeFormat", Locale.getDefault()).format(Date(photo.date))
    }
    val locationText = photo.locationName?.trim()?.takeIf { it.isNotBlank() }
    val photoName = photo.name?.takeIf { it.isNotBlank() }
    val trimmedProfileName = profileName.trim()
    val hasProfile = trimmedProfileName.isNotBlank() || profilePhotoUri.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (hasProfile) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = shotColorScheme.surface,
                    modifier = Modifier.size(32.dp)
                ) {
                    if (profilePhotoUri.isNotBlank()) {
                        AsyncImage(
                            model = profilePhotoUri,
                            contentDescription = trimmedProfileName.ifBlank { "Profile" },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "Profile",
                                tint = shotColorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (trimmedProfileName.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = shotColorScheme.surface,
                        contentColor = shotColorScheme.onSurface,
                        modifier = Modifier.height(26.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = trimmedProfileName,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = GoogleSansFlexRound
                                ),
                                color = shotColorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Order: Calendar, Photo name (with trailing star rating), Location name
        MetadataPill(
            text = dateString.uppercase(),
            icon = Icons.Rounded.CalendarMonth,
            contentDescription = "Date",
            containerColor = shotColorScheme.surface,
            contentColor = shotColorScheme.onSurface
        )

        if (photoName != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetadataPill(
                    text = photoName,
                    icon = Icons.AutoMirrored.Rounded.Label,
                    contentDescription = "Photo name",
                    containerColor = shotColorScheme.surface,
                    contentColor = shotColorScheme.onSurface
                )

                if (photo.rating > 0) {
                    Icon(
                        imageVector = if (photo.rating >= 4) {
                            Icons.Rounded.Star
                        } else {
                            Icons.AutoMirrored.Rounded.StarHalf
                        },
                        contentDescription = "Rating ${photo.rating}",
                        tint = shotColorScheme.surface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (!locationText.isNullOrBlank()) {
            MetadataPill(
                text = locationText,
                icon = Icons.Rounded.LocationOn,
                contentDescription = "Location",
                containerColor = shotColorScheme.surface,
                contentColor = shotColorScheme.onSurface
            )
        }
    }
}

@Composable
private fun MetadataPill(
    text: String,
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            modifier = Modifier.size(32.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            modifier = Modifier.height(26.dp)
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = GoogleSansFlexRound
                    ),
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Coil [Transformation] that pre-blurs the ShotScreen photo backdrop in software via
 * [BitmapBlurHelper].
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
            upscaleToTarget = false,
            downsampleFactor = 1f
        )
    }
}
