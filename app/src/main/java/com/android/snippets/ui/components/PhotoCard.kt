package com.android.snippets.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlexAlignItems
import androidx.compose.foundation.layout.FlexBox
import androidx.compose.foundation.layout.FlexJustifyContent
import androidx.compose.foundation.layout.FlexWrap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.android.snippets.model.Photo
import com.android.snippets.ui.components.PhotoCardIcons
import com.android.snippets.ui.components.PhotoSplitButton
import com.android.snippets.ui.components.SnippetPill
import com.android.snippets.ui.components.SnippetsList
import com.android.snippets.ui.theme.rememberSnippetBackgroundColor
import com.android.snippets.ui.theme.rememberSnippetTextColor
import com.android.snippets.ui.util.Motion
import com.android.snippets.ui.util.hapticCombinedClickable
import com.ln.android.snippets.R
import kotlin.math.abs
import kotlin.math.roundToInt

private val PhotoCardShape = RoundedCornerShape(
    topStart = 16.dp,
    topEnd = 16.dp,
    bottomEnd = 4.dp,
    bottomStart = 4.dp
)

private val CollectionBadgeTabs = setOf("Box", "Home", "Box 1", "Favorites")

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PhotoCard(
    photo: Photo,
    isSelected: Boolean = false,
    userBoxes: List<String> = emptyList(),
    locationNameMap: Map<String, String> = emptyMap(),
    boxIcons: Map<String, String> = emptyMap(),
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    showFavoriteIcon: Boolean = true,
    tab: String? = null,
    expandLocationIcon: Boolean = false,
    expandLabelIcon: Boolean = false,
    expandCalendarIcon: Boolean = false,
    showAddSnippetButton: Boolean = false,
    isExpanded: Boolean = false,
    onAddSnippet: () -> Unit = {},
    onDownload: () -> Unit = {},
    onShare: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onEditPhoto: () -> Unit = {},
    onViewSnippets: () -> Unit = {},
    onDeletePhoto: () -> Unit = {}
) {
    val animatedScale by animateFloatAsState(
        targetValue = if (isSelected) 0.95f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "scale"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            }
            .hapticCombinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        if (photo.uriString.isBlank()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(CardDefaults.shape)
                    .hapticCombinedClickable(
                        interactionSource = interactionSource,
                        onClick = onClick,
                        onLongClick = onLongClick
                    ),
                shape = CardDefaults.shape,
                colors = CardDefaults.cardColors(),
                elevation = CardDefaults.cardElevation()
            ) {
                EmptyPhotoCardContent(
                    snippets = photo.snippets,
                    isSelected = isSelected,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
            }
        } else {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(PhotoCardShape)
                    .hapticCombinedClickable(
                        interactionSource = interactionSource,
                        onClick = onClick,
                        onLongClick = onLongClick
                    ),
                shape = PhotoCardShape,
                colors = CardDefaults.cardColors(),
                elevation = CardDefaults.cardElevation()
            ) {
                PhotoMediaContent(
                    photo = photo,
                    isSelected = isSelected,
                    isExpanded = isExpanded,
                    userBoxes = userBoxes,
                    locationNameMap = locationNameMap,
                    boxIcons = boxIcons,
                    showFavoriteIcon = showFavoriteIcon,
                    tab = tab,
                    expandLocationIcon = expandLocationIcon,
                    expandLabelIcon = expandLabelIcon,
                    expandCalendarIcon = expandCalendarIcon,
                    onAddSnippet = onAddSnippet,
                    onDownload = onDownload,
                    onShare = onShare,
                    onToggleFavorite = onToggleFavorite,
                    onEditPhoto = onEditPhoto,
                    onViewSnippets = onViewSnippets,
                    onDeletePhoto = onDeletePhoto
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            SnippetsList(
                snippets = photo.snippets,
                isSelected = isSelected,
                showAddSnippetButton = showAddSnippetButton,
                onAddSnippet = onAddSnippet,
                onClick = onClick,
                onLongClick = onLongClick
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyPhotoCardContent(
    snippets: List<String>,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        if (snippets.isEmpty()) {
            Icon(
                painter = painterResource(id = R.drawable.ic_text_snippet_off),
                contentDescription = "No snippets",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(36.dp)
            )
        } else {
            val snippetColor = rememberSnippetBackgroundColor()
            val defaultTextColor = rememberSnippetTextColor()
            val pillContainerColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.surfaceContainer else snippetColor,
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "emptyCardSnippetContainerColor"
            )

            FlexBox(
                modifier = Modifier.fillMaxWidth(),
                config = {
                    wrap(FlexWrap.Wrap)
                    justifyContent(FlexJustifyContent.Center)
                    alignItems(FlexAlignItems.Center)
                    gap(4.dp)
                    maxItemsInEachLine(4)
                }
            ) {
                snippets.forEach { snippet ->
                    SnippetPill(
                        snippet = snippet,
                        isSelected = isSelected,
                        onClick = onClick,
                        onLongClick = onLongClick,
                        containerColor = pillContainerColor,
                        defaultTextColor = defaultTextColor,
                        textStyle = MaterialTheme.typography.titleMedium,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.padding(4.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PhotoMediaContent(
    photo: Photo,
    isSelected: Boolean,
    isExpanded: Boolean,
    userBoxes: List<String>,
    locationNameMap: Map<String, String>,
    boxIcons: Map<String, String>,
    showFavoriteIcon: Boolean,
    tab: String?,
    expandLocationIcon: Boolean,
    expandLabelIcon: Boolean,
    expandCalendarIcon: Boolean,
    onAddSnippet: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEditPhoto: () -> Unit,
    onViewSnippets: () -> Unit,
    onDeletePhoto: () -> Unit
) {
    val selectionBlurRadius by animateDpAsState(
        targetValue = if (isSelected) 18.dp else 0.dp,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "photoSelectionBlur"
    )
    val selectionOverlayAlpha by animateFloatAsState(
        targetValue = if (isSelected) 0.28f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "photoSelectionOverlayAlpha"
    )
    val expansionProgress by animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0f,
        animationSpec = if (isExpanded) {
            MaterialTheme.motionScheme.slowSpatialSpec()
        } else {
            MaterialTheme.motionScheme.defaultSpatialSpec()
        },
        label = "photoExpandProgress"
    )
    val circleBadgesAlpha by animateFloatAsState(
        targetValue = if (isExpanded) 0f else 1f,
        animationSpec = if (isExpanded) {
            MaterialTheme.motionScheme.fastEffectsSpec()
        } else {
            MaterialTheme.motionScheme.defaultEffectsSpec()
        },
        label = "photoCircleBadgesAlpha"
    )

    var imageRatio by remember(photo.id, photo.aspectRatio) { mutableStateOf(photo.aspectRatio) }
    val ratio = (imageRatio ?: photo.aspectRatio ?: 1f).coerceAtLeast(0.1f)

    val photoModifier = Modifier
        .fillMaxWidth()
        .layout { measurable, constraints ->
            val collapsedHeightPx = 240.dp.roundToPx()
            val widthPx = if (constraints.hasBoundedWidth) constraints.maxWidth else collapsedHeightPx
            val expandedHeightPx = (widthPx / ratio).roundToInt().coerceAtLeast(1)
            val animatedHeightPx = (collapsedHeightPx + (expandedHeightPx - collapsedHeightPx) * expansionProgress)
                .roundToInt()
                .coerceIn(
                    constraints.minHeight.coerceAtLeast(1),
                    constraints.maxHeight.coerceAtLeast(1)
                )
            val placeable = measurable.measure(
                constraints.copy(
                    minWidth = widthPx,
                    maxWidth = widthPx,
                    minHeight = animatedHeightPx,
                    maxHeight = animatedHeightPx
                )
            )
            layout(placeable.width, placeable.height) {
                placeable.placeRelative(0, 0)
            }
        }

    Box(
        modifier = photoModifier.clip(PhotoCardShape),
        contentAlignment = Alignment.Center
    ) {
        val context = LocalContext.current
        val imageRequest = remember(photo.uriString) {
            val cardCacheKey = "${photo.uriString}_card"
            ImageRequest.Builder(context)
                .data(photo.uriString)
                .crossfade(false)
                .memoryCacheKey(cardCacheKey)
                .placeholderMemoryCacheKey(cardCacheKey)
                .build()
        }

        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onSuccess = { state ->
                val w = state.result.image.width
                val h = state.result.image.height
                if (w > 0 && h > 0) {
                    val trueRatio = w.toFloat() / h.toFloat()
                    if (imageRatio == null || abs((imageRatio ?: 0f) - trueRatio) > 0.01f) {
                        imageRatio = trueRatio
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .then(if (selectionBlurRadius > 0.dp) Modifier.blur(selectionBlurRadius) else Modifier)
        )

        if (selectionOverlayAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = selectionOverlayAlpha))
            )
        }

        val showCollectionBadges = tab in CollectionBadgeTabs
        val validCollections = remember(photo.collections, userBoxes, showCollectionBadges) {
            if (showCollectionBadges) {
                photo.collections.filter { userBoxes.isEmpty() || it in userBoxes }
            } else {
                emptyList()
            }
        }
        val locationName = remember(photo.locationName, photo.locationLink, locationNameMap) {
            val rawName = photo.locationName?.trim()?.takeIf { it.isNotBlank() }
                ?: photo.locationLink?.let { locationNameMap[it] }
            rawName?.takeIf {
                !it.startsWith("http://", ignoreCase = true) &&
                    !it.startsWith("https://", ignoreCase = true)
            }
        }

        PhotoCardIcons(
            photo = photo,
            validCollections = validCollections,
            boxIcons = boxIcons,
            locationName = locationName,
            showFavoriteIcon = showFavoriteIcon,
            expandLocationIcon = expandLocationIcon,
            expandLabelIcon = expandLabelIcon,
            expandCalendarIcon = expandCalendarIcon,
            alpha = circleBadgesAlpha
        )

        AnimatedVisibility(
            visible = isExpanded && !isSelected,
            enter = Motion.scaleFadeEnter(initialScale = 0.85f),
            exit = Motion.fastScaleFadeExit(targetScale = 0.82f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            PhotoSplitButton(
                photo = photo,
                onAdd = onAddSnippet,
                onDownload = onDownload,
                onShare = onShare,
                onToggleFavorite = onToggleFavorite,
                onEditPhoto = onEditPhoto,
                onSnippets = onViewSnippets,
                onDelete = onDeletePhoto
            )
        }
    }
}
