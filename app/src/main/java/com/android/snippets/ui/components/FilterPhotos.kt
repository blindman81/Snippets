package com.android.snippets.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ln.android.snippets.R
import com.android.snippets.logic.PhotoSearchHelper
import com.android.snippets.model.Photo
import com.android.snippets.ui.util.LocationUtils
import com.android.snippets.ui.util.rememberSpringHorizontalOverscrollEffect
import com.android.snippets.viewmodel.SnippetsUiState
import com.android.snippets.viewmodel.SnippetsViewModel

/**
 * Secondary filter tabs displayed in Search, ordered as Snippets, Ratings, Location, and Names.
 */
enum class FilterPhotoTab(val label: String) {
    SNIPPETS("Snippets"),
    RATINGS("Ratings"),
    LOCATION("Location"),
    NAMES("Names")
}

/**
 * Box-scoped filter chip lists for the Ratings, Location, and Names search tabs.
 */
data class FilterPhotosData(
    val ratingChips: List<String>,
    val locationChips: List<String>,
    val photoNameChips: List<String>
)

/**
 * Computes [FilterPhotosData] dynamically for the photos belonging to [activeCategory].
 */
@Composable
fun rememberFilterPhotosData(
    photos: List<Photo>,
    activeCategory: String,
    boxIcons: Map<String, String>,
    locationNameMap: Map<String, String>
): FilterPhotosData {
    val photosInBox = remember(photos, activeCategory, boxIcons) {
        PhotoSearchHelper.filterPhotosByTab(photos, activeCategory, boxIcons)
    }
    val ratingChips = remember(photosInBox) {
        (5 downTo 1)
            .filter { rating -> photosInBox.any { it.rating == rating } }
            .map { rating -> if (rating == 1) "1 Star" else "$rating Stars" }
    }
    val locationChips = remember(photosInBox, locationNameMap) {
        repeatedChips(
            photosInBox.asSequence().mapNotNull { photo ->
                val raw = photo.locationName?.trim()?.takeIf { it.isNotBlank() }
                    ?: photo.locationLink?.let { locationNameMap[it]?.trim()?.takeIf { name -> name.isNotBlank() } }
                    ?: photo.locationLink?.let { LocationUtils.extractPlaceNameFromLink(it)?.trim()?.takeIf { name -> name.isNotBlank() } }
                    ?: photo.locationLink?.trim()?.takeIf {
                        !it.startsWith("http://", ignoreCase = true) &&
                            !it.startsWith("https://", ignoreCase = true) &&
                            it.isNotBlank()
                    }
                raw?.let { LocationUtils.cleanLocationName(it).trim().takeIf { name -> name.isNotBlank() } }
            }
        )
    }
    val photoNameChips = remember(photosInBox) {
        repeatedChips(
            photosInBox.asSequence().mapNotNull { it.name?.trim()?.takeIf { name -> name.isNotBlank() } }
        )
    }
    return remember(ratingChips, locationChips, photoNameChips) {
        FilterPhotosData(
            ratingChips = ratingChips,
            locationChips = locationChips,
            photoNameChips = photoNameChips
        )
    }
}

private fun repeatedChips(labels: Sequence<String>): List<String> {
    val firstDisplay = LinkedHashMap<String, String>()
    val counts = HashMap<String, Int>()
    for (label in labels) {
        val key = label.lowercase()
        firstDisplay.putIfAbsent(key, label)
        counts[key] = (counts[key] ?: 0) + 1
    }
    return counts.entries
        .asSequence()
        .filter { it.value > 1 }
        .mapNotNull { firstDisplay[it.key] }
        .sortedWith(String.CASE_INSENSITIVE_ORDER)
        .toList()
}

/**
 * Swipeable [HorizontalPager] hosting all [FilterPhotoTab] pages (Snippets, Ratings, Location, Names).
 */
@Composable
fun FilterPhotosPager(
    pagerState: PagerState,
    viewModel: SnippetsViewModel,
    uiState: SnippetsUiState,
    filterData: FilterPhotosData,
    snippetsListState: LazyListState,
    ratingsListState: LazyListState,
    locationListState: LazyListState,
    photoNameListState: LazyListState,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    onChipClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val pageOverscrollEffect = rememberSpringHorizontalOverscrollEffect(pagerState = pagerState)
    HorizontalPager(
        state = pagerState,
        key = { page -> FilterPhotoTab.entries[page].name },
        beyondViewportPageCount = 1,
        overscrollEffect = pageOverscrollEffect,
        modifier = modifier.fillMaxSize()
    ) { page ->
        when (FilterPhotoTab.entries[page]) {
            FilterPhotoTab.SNIPPETS -> {
                SnippetsChips(
                    viewModel = viewModel,
                    uiState = uiState,
                    lazyListState = snippetsListState,
                    topPadding = topPadding,
                    bottomPadding = bottomPadding,
                    onSnippetClick = onChipClick
                )
            }
            FilterPhotoTab.RATINGS -> {
                PhotoFilterChips(
                    items = filterData.ratingChips,
                    listState = ratingsListState,
                    topPadding = topPadding,
                    bottomPadding = bottomPadding,
                    leadingIcon = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_star_rating),
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                        )
                    },
                    onChipClick = onChipClick
                )
            }
            FilterPhotoTab.LOCATION -> {
                PhotoFilterChips(
                    items = filterData.locationChips,
                    listState = locationListState,
                    topPadding = topPadding,
                    bottomPadding = bottomPadding,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                        )
                    },
                    onChipClick = onChipClick
                )
            }
            FilterPhotoTab.NAMES -> {
                PhotoFilterChips(
                    items = filterData.photoNameChips,
                    listState = photoNameListState,
                    topPadding = topPadding,
                    bottomPadding = bottomPadding,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Label,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                        )
                    },
                    onChipClick = onChipClick
                )
            }
        }
    }
}
