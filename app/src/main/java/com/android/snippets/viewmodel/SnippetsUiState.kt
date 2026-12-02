package com.android.snippets.viewmodel

import com.android.snippets.logic.ParsedSearchQuery
import com.android.snippets.logic.SearchQueryParser
import com.android.snippets.model.Photo
import com.android.snippets.model.PhotoSortType
import com.android.snippets.model.SnippetSortType
import java.util.Calendar

/**
 * Immutable UI State for Snippets following Google's Unidirectional Data Flow (UDF) pattern.
 * Encapsulates the entire presentation state of the library and main screens.
 */
data class SnippetsUiState(
    val photos: List<Photo> = emptyList(),
    val isInitialLoading: Boolean = true,
    val userBoxes: List<String> = emptyList(),
    val boxOrder: List<String> = emptyList(),
    val boxIcons: Map<String, String> = emptyMap(),
    val libraryCurrentTab: String = "Box",
    val activePhotoId: String? = null,
    val searchQuery: String = "",
    val selectedFilterSnippets: List<String> = emptyList(),
    val selectedPhotoIds: Set<String> = emptySet(),
    val forceSelectionMode: Boolean = false,
    val isBusy: Boolean = false,
    val isAddingPhotos: Boolean = false,
    val isCuratingMemories: Boolean = false,
    val showBulkDeleteModal: Boolean = false,
    val showRequestTileDialog: Boolean = false,
    val showBulkAddToBoxDialog: Boolean = false,
    val showCreateDialog: Boolean = false,
    val editingBoxEmoji: String? = null,
    val editingEmojiPreview: String? = null,
    val emojiKeyboardRequestCount: Long = 0L,
    val pendingBoxAssignment: String? = null,
    val pendingBoxRemoval: String? = null,
    val photoSortType: PhotoSortType = PhotoSortType.DateNewest,
    val boxPhotoSortTypes: Map<String, PhotoSortType> = emptyMap(),
    val snippetSortType: SnippetSortType = SnippetSortType.New,
    val isSortAscending: Boolean = true,
    val snackbarMessage: String? = null,
    val snackbarActionLabel: String? = null,
    val onSnackbarAction: (() -> Unit)? = null,
    val snackbarToken: Long = 0L,
    val scrollToTopTrigger: Long = 0L,
    val pendingRecapLaunch: SnippetsViewModel.RecapLaunchEvent? = null,
    val recapTitle: String = "This Month",
    val recapPhotos: List<Photo> = emptyList(),
    val isYearlyRecap: Boolean = false,
    val recapMonth: Int = Calendar.getInstance().get(Calendar.MONTH),
    val recapYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val lastSeenYearlyRecapYear: Int = -1,
    val lastSeenMonthlyRecapPeriod: String = "",
    val snippetFirstSeenTimes: Map<String, Long> = emptyMap(),
    val filteringCategory: String? = null,
    val hasPromptedNotificationPermission: Boolean = false,
    val hasRequestedTileService: Boolean = false,
    val requestNotificationPermission: Boolean = false,
    val pendingFavoriteIntent: Boolean = false,
    val pendingAddPhotoIntentToken: Long = 0L,
    val locationNameMap: Map<String, String> = emptyMap(),
    val allUniqueLocations: List<String> = emptyList(),
    val allUniqueSnippets: List<String> = emptyList(),
    val showSnippetPhotoCount: Boolean = false
) {

    val isSelectionMode: Boolean
        get() = forceSelectionMode || selectedPhotoIds.isNotEmpty() || pendingBoxAssignment != null || pendingBoxRemoval != null

    val orderedBoxes: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        com.android.snippets.logic.BoxManager.computeOrderedBoxes(boxOrder, userBoxes)
    }

    val isSearching: Boolean
        get() = searchQuery.isNotBlank()

    val isFiltering: Boolean
        get() = selectedFilterSnippets.isNotEmpty()

    val activePhoto: Photo?
        get() = photos.find { it.id == activePhotoId }

    val isAllSelectedFavorited: Boolean
        get() = selectedPhotoIds.isNotEmpty() && selectedPhotoIds.all { id -> photos.find { it.id == id }?.isFavorite == true }

    val parsedSearchQuery: ParsedSearchQuery by lazy(LazyThreadSafetyMode.PUBLICATION) {
        SearchQueryParser.parseSearchQuery(searchQuery)
    }

    val currentSearchSortType: PhotoSortType?
        get() = parsedSearchQuery.directives.lastOrNull()?.sortType

    val effectivePhotoSortType: PhotoSortType
        get() = currentSearchSortType ?: photoSortType

    fun getEffectivePhotoSortTypeFor(tab: String): PhotoSortType {
        return currentSearchSortType ?: if (tab == "Box" || tab == "Library") photoSortType else boxPhotoSortTypes[tab] ?: PhotoSortType.DateNewest
    }

    fun getFilteredPhotosForTab(tab: String): List<Photo> {
        val parsed = parsedSearchQuery
        val hasSearchCriteria = parsed.textTokens.isNotEmpty() || parsed.directives.isNotEmpty()
        val baseList = com.android.snippets.logic.PhotoSearchHelper.filterPhotos(
            photos = photos,
            parsed = parsed,
            selectedFilterSnippets = selectedFilterSnippets,
            locationNameMap = locationNameMap,
            tab = tab,
            boxIcons = boxIcons
        )
        val effectiveSort = getEffectivePhotoSortTypeFor(tab)
        return if (!hasSearchCriteria && selectedFilterSnippets.isEmpty() && effectiveSort == PhotoSortType.DateNewest) {
            baseList
        } else {
            com.android.snippets.logic.PhotoSearchHelper.sortPhotos(baseList, effectiveSort)
        }
    }

    val filteredPhotos: List<Photo> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        getFilteredPhotosForTab("Box")
    }
}
