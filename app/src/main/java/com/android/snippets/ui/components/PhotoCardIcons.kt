package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.StarHalf
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.snippets.logic.BoxManager
import com.android.snippets.model.Photo
import com.android.snippets.ui.util.Motion
import com.ln.android.snippets.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CardDateFormat = ThreadLocal.withInitial { SimpleDateFormat("EEE, d MMM", Locale.getDefault()) }
private val CardIconContainerSize = 32.dp
private val BadgeIconSize = 16.dp

/**
 * Renders all collapsed-state corner badges and expandable pill icons overlaid on a [PhotoCard].
 */
@Composable
fun PhotoCardIcons(
    photo: Photo,
    validCollections: List<String>,
    boxIcons: Map<String, String>,
    locationName: String?,
    showFavoriteIcon: Boolean,
    expandLocationIcon: Boolean,
    expandLabelIcon: Boolean,
    expandCalendarIcon: Boolean,
    alwaysShowCardBadges: Boolean = true,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    if (alpha <= 0f) return

    val iconColor = MaterialTheme.colorScheme.onSurface
    val containerColor = MaterialTheme.colorScheme.surfaceBright
    val formattedDate = remember(photo.date) {
        CardDateFormat.get()?.format(Date(photo.date)).orEmpty()
    }

    val haptic = LocalHapticFeedback.current
    var isBadgesExpanded by remember("${photo.id}_badges", alwaysShowCardBadges) {
        mutableStateOf(alwaysShowCardBadges)
    }
    val hasExpandableBadges = validCollections.isNotEmpty() || (photo.isFavorite && showFavoriteIcon)

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
    ) {
        if (photo.rating > 0 || (isBadgesExpanded && hasExpandableBadges)) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
                    .height(CardIconContainerSize)
                    .widthIn(min = CardIconContainerSize)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = hasExpandableBadges,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            isBadgesExpanded = !isBadgesExpanded
                        }
                    ),
                shape = CircleShape,
                color = containerColor,
                contentColor = iconColor
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedVisibility(
                        visible = isBadgesExpanded && hasExpandableBadges,
                        enter = Motion.horizontalChipExpandEnter(expandFrom = Alignment.Start),
                        exit = Motion.horizontalChipShrinkExit(shrinkTowards = Alignment.Start)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            validCollections.forEach { collection ->
                                PhotoCardCollectionBadge(
                                    collection = collection,
                                    boxIcons = boxIcons,
                                    iconColor = iconColor
                                )
                            }

                            if (photo.isFavorite && showFavoriteIcon) {
                                PhotoCardBadgeSlot {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = "Favorite",
                                        tint = iconColor,
                                        modifier = Modifier.size(BadgeIconSize)
                                    )
                                }
                            }
                        }
                    }

                    if (photo.rating > 0) {
                        PhotoCardBadgeSlot {
                            Icon(
                                imageVector = if (photo.rating >= 4) {
                                    Icons.Rounded.Star
                                } else {
                                    Icons.AutoMirrored.Rounded.StarHalf
                                },
                                contentDescription = "Rating ${photo.rating}",
                                tint = iconColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        ExpandableCardPillIcon(
            icon = Icons.Rounded.CalendarMonth,
            text = formattedDate,
            contentDescription = "Photo date",
            iconColor = iconColor,
            containerColor = containerColor,
            modifier = Modifier.align(Alignment.TopEnd),
            alignEnd = true,
            defaultExpanded = expandCalendarIcon,
            key = "${photo.id}_date"
        )

        val photoName = photo.name
        if (!photoName.isNullOrBlank()) {
            ExpandableCardPillIcon(
                icon = Icons.AutoMirrored.Rounded.Label,
                text = photoName,
                contentDescription = "Photo name",
                iconColor = iconColor,
                containerColor = containerColor,
                modifier = Modifier.align(Alignment.BottomStart),
                defaultExpanded = expandLabelIcon,
                key = "${photo.id}_name"
            )
        }

        if (!locationName.isNullOrBlank()) {
            ExpandableCardPillIcon(
                icon = ImageVector.vectorResource(R.drawable.ic_location_on_filled),
                text = locationName,
                contentDescription = "Photo location",
                iconColor = iconColor,
                containerColor = containerColor,
                modifier = Modifier.align(Alignment.BottomEnd),
                alignEnd = true,
                defaultExpanded = expandLocationIcon,
                key = "${photo.id}_location"
            )
        }
    }
}

@Composable
private fun PhotoCardBadgeSlot(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.size(CardIconContainerSize),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
private fun PhotoCardCollectionBadge(
    collection: String,
    boxIcons: Map<String, String>,
    iconColor: Color
) {
    val iconOrEmoji = BoxManager.getBoxIcon(
        box = collection,
        editingBoxEmoji = null,
        editingEmojiPreview = null,
        boxIcons = boxIcons
    )
    PhotoCardBadgeSlot {
        when (iconOrEmoji) {
            is String -> Text(
                text = iconOrEmoji,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
            is ImageVector -> Icon(
                imageVector = iconOrEmoji,
                contentDescription = collection,
                tint = iconColor,
                modifier = Modifier.size(BadgeIconSize)
            )
            is Int -> Icon(
                painter = painterResource(id = iconOrEmoji),
                contentDescription = collection,
                tint = iconColor,
                modifier = Modifier.size(BadgeIconSize)
            )
            else -> Icon(
                painter = painterResource(id = R.drawable.ic_box),
                contentDescription = collection,
                tint = iconColor,
                modifier = Modifier.size(BadgeIconSize)
            )
        }
    }
}

@Composable
fun ExpandableCardPillIcon(
    icon: ImageVector,
    text: String,
    contentDescription: String,
    iconColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    defaultExpanded: Boolean = false,
    key: Any? = null,
    maxChars: Int = 25
) {
    val haptic = LocalHapticFeedback.current
    var isExpanded by remember(key, defaultExpanded) { mutableStateOf(defaultExpanded) }

    val displayText = remember(text, maxChars) {
        if (maxChars > 0 && text.length > maxChars) text.take(maxChars) else text
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        contentColor = iconColor,
        modifier = modifier
            .padding(16.dp)
            .height(CardIconContainerSize)
            .widthIn(min = CardIconContainerSize)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    isExpanded = !isExpanded
                }
            )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (alignEnd) {
                ExpandablePillText(
                    visible = isExpanded,
                    text = displayText,
                    textColor = iconColor,
                    alignEnd = true
                )
                ExpandablePillIconBox(icon = icon, contentDescription = contentDescription, iconColor = iconColor)
            } else {
                ExpandablePillIconBox(icon = icon, contentDescription = contentDescription, iconColor = iconColor)
                ExpandablePillText(
                    visible = isExpanded,
                    text = displayText,
                    textColor = iconColor,
                    alignEnd = false
                )
            }
        }
    }
}

@Composable
private fun ExpandablePillIconBox(
    icon: ImageVector,
    contentDescription: String,
    iconColor: Color
) {
    Box(
        modifier = Modifier.size(CardIconContainerSize),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun ExpandablePillText(
    visible: Boolean,
    text: String,
    textColor: Color,
    alignEnd: Boolean
) {
    AnimatedVisibility(
        visible = visible,
        enter = Motion.horizontalChipExpandEnter(
            expandFrom = if (alignEnd) Alignment.End else Alignment.Start
        ),
        exit = Motion.horizontalChipShrinkExit(
            shrinkTowards = if (alignEnd) Alignment.End else Alignment.Start
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.padding(
                start = if (alignEnd) 8.dp else 2.dp,
                end = if (alignEnd) 2.dp else 8.dp
            )
        )
    }
}
