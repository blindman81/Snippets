package com.android.snippets.viewmodel

import android.app.Application
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import com.android.snippets.service.AddPhotoTileService
import com.ln.android.snippets.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.android.snippets.logic.SnippetStyleHelper
import com.android.snippets.ui.util.PhotoCardExporter
import com.android.snippets.model.Photo
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.app.backup.BackupManager
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.widget.Toast
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import com.android.snippets.data.DatabasePreloader
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Size
import com.android.snippets.data.preferences.UserPreferencesRepository
import com.android.snippets.data.repository.PhotoRepository
import com.android.snippets.data.repository.CollectionRepository
import com.android.snippets.data.repository.RemoteShotsRepository
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

typealias SnippetSortType = com.android.snippets.model.SnippetSortType
typealias PhotoSortType = com.android.snippets.model.PhotoSortType

@HiltViewModel
class SnippetsViewModel @Inject constructor(
    application: Application,
    val photoRepository: PhotoRepository,
    val collectionRepository: CollectionRepository,
    val userPreferencesRepository: UserPreferencesRepository,
    private val remoteShotsRepository: RemoteShotsRepository
) : AndroidViewModel(application) {

    sealed interface PendingExportRequest {
        data class SavePhoto(val photo: Photo, val isDark: Boolean, val bgColor: Int) : PendingExportRequest
        data class SharePhoto(val photo: Photo, val isDark: Boolean, val bgColor: Int) : PendingExportRequest
        data object ShareSelected : PendingExportRequest
    }

    private sealed interface ImportOutcome {
        data class UpdatedDuplicate(val photo: Photo) : ImportOutcome
        data class NewPhoto(val photo: Photo) : ImportOutcome
        data class UnchangedDuplicate(val id: String) : ImportOutcome
    }

    companion object {
        @Volatile
        var cachedPhotos: List<Photo> = emptyList()
        @Volatile
        var cachedSnippetFirstSeenTimes: Map<String, Long> = emptyMap()
        @Volatile
        var cachedUniqueLocations: List<String> = emptyList()
        @Volatile
        var cachedAllUniqueSnippets: List<String> = emptyList()

        fun rebuildSnippetFirstSeenTimes(source: List<Photo>): Map<String, Long> =
            com.android.snippets.logic.SnippetManager.rebuildSnippetFirstSeenTimes(source)

        private const val PRELOAD_PHOTO_COUNT = 24
        private const val CARD_PRELOAD_MAX_PX = 720
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var lastPersistedPhotosById: Map<String, Photo> = emptyMap()

    private var derivedRecomputeJob: kotlinx.coroutines.Job? = null

    private val _uiState = MutableStateFlow(
        if (cachedPhotos.isNotEmpty()) {
            val initialSnippets = if (cachedAllUniqueSnippets.isNotEmpty()) {
                cachedAllUniqueSnippets
            } else {
                com.android.snippets.logic.SnippetManager.extractAllUniqueSnippets(
                    cachedPhotos,
                    SnippetSortType.New,
                    cachedSnippetFirstSeenTimes
                )
            }
            val uniqueLocs = if (cachedUniqueLocations.isNotEmpty()) {
                cachedUniqueLocations
            } else {
                com.android.snippets.ui.util.LocationUtils.buildUniqueLocations(cachedPhotos)
            }
            SnippetsUiState(
                photos = cachedPhotos,
                snippetFirstSeenTimes = cachedSnippetFirstSeenTimes,
                allUniqueLocations = uniqueLocs,
                allUniqueSnippets = initialSnippets,
                isInitialLoading = false
            )
        } else {
            SnippetsUiState()
        }
    )
    val uiState: StateFlow<SnippetsUiState> = _uiState.asStateFlow()

    var photos: List<Photo>
        get() = _uiState.value.photos
        private set(value) {
            setPhotosInternal(value, recomputeDerived = true)
        }

    private fun updateSinglePhoto(photoId: String, transform: (Photo) -> Photo) {
        val currentList = _uiState.value.photos
        var updatedPhoto: Photo? = null
        val newList = currentList.map { photo ->
            if (photo.id == photoId) {
                transform(photo).also { updatedPhoto = it }
            } else {
                photo
            }
        }
        val target = updatedPhoto ?: return
        setPhotosInternal(newList, recomputeDerived = false)
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                storageMutex.withLock {
                    try {
                        val dbPhoto = photoRepository.getPhotoById(target.id)
                        val merged = if (dbPhoto != null && dbPhoto.isViewed && (!target.isViewed || dbPhoto.lastViewedTime > target.lastViewedTime)) {
                            target.copy(isViewed = true, lastViewedTime = dbPhoto.lastViewedTime)
                        } else {
                            target
                        }
                        photoRepository.updatePhoto(merged)
                        lastPersistedPhotosById = lastPersistedPhotosById + (merged.id to merged)
                        syncRemoteShot(previous = dbPhoto, updated = merged)
                        if (merged != target) {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                val latestList = _uiState.value.photos.map { if (it.id == merged.id) merged else it }
                                setPhotosInternal(latestList, recomputeDerived = false)
                            }
                        }
                        BackupManager(getApplication()).dataChanged()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    private fun setPhotosInternal(value: List<Photo>, recomputeDerived: Boolean) {
        cachedPhotos = value
        if (!recomputeDerived) {
            _uiState.update { it.copy(photos = value) }
            return
        }

        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            _uiState.update { it.copy(photos = value) }
            val sortType = _uiState.value.snippetSortType
            val firstSeen = _uiState.value.snippetFirstSeenTimes
            derivedRecomputeJob?.cancel()
            derivedRecomputeJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
                val uniqueLocs = com.android.snippets.ui.util.LocationUtils.buildUniqueLocations(value)
                val allSnippets = com.android.snippets.logic.SnippetManager.extractAllUniqueSnippets(
                    value,
                    sortType,
                    firstSeen
                )
                cachedUniqueLocations = uniqueLocs
                cachedAllUniqueSnippets = allSnippets
                _uiState.update {
                    if (it.photos === value) {
                        it.copy(
                            allUniqueLocations = uniqueLocs,
                            allUniqueSnippets = allSnippets
                        )
                    } else {
                        it
                    }
                }
            }
        } else {
            val uniqueLocs = com.android.snippets.ui.util.LocationUtils.buildUniqueLocations(value)
            val allSnippets = com.android.snippets.logic.SnippetManager.extractAllUniqueSnippets(
                value,
                _uiState.value.snippetSortType,
                _uiState.value.snippetFirstSeenTimes
            )
            cachedUniqueLocations = uniqueLocs
            cachedAllUniqueSnippets = allSnippets
            _uiState.update {
                it.copy(
                    photos = value,
                    allUniqueLocations = uniqueLocs,
                    allUniqueSnippets = allSnippets
                )
            }
        }
    }

    var isInitialLoading: Boolean
        get() = _uiState.value.isInitialLoading
        private set(value) { _uiState.update { it.copy(isInitialLoading = value) } }

    var userBoxes: List<String>
        get() = _uiState.value.userBoxes
        private set(value) { _uiState.update { it.copy(userBoxes = value) } }

    var homeCurrentTab: String
        get() = _uiState.value.homeCurrentTab
        set(value) { _uiState.update { it.copy(homeCurrentTab = value) } }

    var activePhotoId: String?
        get() = _uiState.value.activePhotoId
        set(value) {
            _uiState.update {
                it.copy(
                    activePhotoId = value,
                    activePhotoTab = if (value == null) null else it.activePhotoTab
                )
            }
        }

    var searchQuery: String
        get() = _uiState.value.searchQuery
        set(value) { _uiState.update { it.copy(searchQuery = value) } }

    val isSearching: Boolean
        get() = _uiState.value.isSearching

    val isFiltering: Boolean
        get() = _uiState.value.isFiltering

    var isBusy: Boolean
        get() = _uiState.value.isBusy
        set(value) { _uiState.update { it.copy(isBusy = value) } }

    var isAddingPhotos: Boolean
        get() = _uiState.value.isAddingPhotos
        set(value) { _uiState.update { it.copy(isAddingPhotos = value) } }

    var isCuratingShots: Boolean
        get() = _uiState.value.isCuratingShots
        set(value) { _uiState.update { it.copy(isCuratingShots = value) } }

    var selectedFilterSnippets: List<String>
        get() = _uiState.value.selectedFilterSnippets
        set(value) { _uiState.update { it.copy(selectedFilterSnippets = value) } }

    var scrollToTopTrigger: Long
        get() = _uiState.value.scrollToTopTrigger
        private set(value) { _uiState.update { it.copy(scrollToTopTrigger = value) } }

    fun requestScrollToTop() {
        _uiState.update { it.copy(scrollToTopTrigger = System.currentTimeMillis()) }
    }

    fun scrollToTop() {
        requestScrollToTop()
    }

    fun toggleFilterSnippet(snippet: String) {
        val currentFilters = _uiState.value.selectedFilterSnippets
        val wasSelected = currentFilters.any { it.equals(snippet, ignoreCase = true) }
        val updatedFilters = if (wasSelected) {
            currentFilters.filter { !it.equals(snippet, ignoreCase = true) }
        } else {
            if (currentFilters.size >= 6) {
                showSnackbar("Upto 6 Chips!")
                return
            }
            currentFilters + snippet
        }
        _uiState.update { it.copy(selectedFilterSnippets = updatedFilters, scrollToTopTrigger = System.currentTimeMillis()) }
        saveFilterState()
    }

    fun getMatchingSnippetsCount(photo: Photo): Int =
        com.android.snippets.logic.SnippetManager.getMatchingSnippetsCount(photo, _uiState.value.selectedFilterSnippets)

    var showCreateDialog: Boolean
        get() = _uiState.value.showCreateDialog
        set(value) { _uiState.update { it.copy(showCreateDialog = value) } }

    var editingBoxEmoji: String?
        get() = _uiState.value.editingBoxEmoji
        set(value) { _uiState.update { it.copy(editingBoxEmoji = value) } }

    var editingEmojiPreview: String?
        get() = _uiState.value.editingEmojiPreview
        set(value) { _uiState.update { it.copy(editingEmojiPreview = value) } }

    var boxIcons: Map<String, String>
        get() = _uiState.value.boxIcons
        set(value) { _uiState.update { it.copy(boxIcons = value) } }

    var boxNames: Map<String, String>
        get() = _uiState.value.boxNames
        private set(value) { _uiState.update { it.copy(boxNames = value) } }

    var snippetFirstSeenTimes: Map<String, Long>
        get() = _uiState.value.snippetFirstSeenTimes
        private set(value) { _uiState.update { it.copy(snippetFirstSeenTimes = value) } }

    var filteringCategory: String?
        get() = _uiState.value.filteringCategory
        set(value) { _uiState.update { it.copy(filteringCategory = value) } }

    var snackbarMessage: String?
        get() = _uiState.value.snackbarMessage
        set(value) { _uiState.update { it.copy(snackbarMessage = value) } }

    var snackbarActionLabel: String?
        get() = _uiState.value.snackbarActionLabel
        set(value) { _uiState.update { it.copy(snackbarActionLabel = value) } }

    var onSnackbarAction: (() -> Unit)?
        get() = _uiState.value.onSnackbarAction
        set(value) { _uiState.update { it.copy(onSnackbarAction = value) } }

    var snackbarToken: Long
        get() = _uiState.value.snackbarToken
        set(value) { _uiState.update { it.copy(snackbarToken = value) } }

    fun showSnackbar(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        _uiState.update {
            it.copy(
                snackbarMessage = message,
                snackbarActionLabel = actionLabel,
                onSnackbarAction = onAction,
                snackbarToken = it.snackbarToken + 1
            )
        }
    }

    fun requestAddSnippet(
        photo: Photo,
        onShowNameModal: (Photo) -> Unit,
        onShowAddModal: (Photo) -> Unit
    ) {
        val targetPhoto = photos.find { it.id == photo.id } ?: photo
        com.android.snippets.logic.SnippetManager.validateAndExecuteAddSnippet(
            photo = targetPhoto,
            showSnackbar = { message, actionLabel, onAction ->
                showSnackbar(message, actionLabel, onAction)
            },
            onShowNameModal = { p ->
                val latest = photos.find { it.id == p.id } ?: p
                onShowNameModal(latest)
            },
            onShowAddModal = onShowAddModal
        )
    }

    fun createNewBox(): String {
        val newName = com.android.snippets.logic.BoxManager.generateNextBoxName(userBoxes)
        userBoxes = userBoxes + newName
        boxIcons = boxIcons + (newName to "")
        val currentOrder = _uiState.value.boxOrder
        if (currentOrder.isNotEmpty()) {
            val updatedOrder = com.android.snippets.logic.BoxManager.computeOrderedBoxes(currentOrder, userBoxes)
            _uiState.update { it.copy(boxOrder = updatedOrder) }
            saveBoxOrder(updatedOrder)
        }
        saveCollections()
        homeCurrentTab = newName
        navigateHome()
        return newName
    }

    private fun saveBoxOrder(order: List<String>) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                userPreferencesRepository.updateBoxOrderJson(json.encodeToString(order))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    @Volatile
    private var pendingBoxNameSaves = 0

    @Volatile
    private var pendingHomeBoxIconSaves = 0

    fun renameBox(box: String, newName: String?) {
        val normalizedBox = if (box == "Home") "Box" else box
        if (normalizedBox != "Box" && !userBoxes.contains(normalizedBox)) return

        val trimmed = newName?.trim()?.take(15)?.takeIf { it.isNotBlank() }
        val updatedNames = _uiState.value.boxNames.toMutableMap()
        if (normalizedBox == "Box") {
            updatedNames.remove("Home")
        }
        if (trimmed != null) {
            updatedNames[normalizedBox] = trimmed
        } else {
            updatedNames.remove(normalizedBox)
        }
        boxNames = updatedNames
        saveBoxNames(updatedNames)
    }

    private fun saveBoxNames(names: Map<String, String>) {
        pendingBoxNameSaves++
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                userPreferencesRepository.updateBoxNamesJson(json.encodeToString(names))
                BackupManager(getApplication()).dataChanged()
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    pendingBoxNameSaves = (pendingBoxNameSaves - 1).coerceAtLeast(0)
                }
            }
        }
    }

    fun startEditingBoxEmoji(box: String) {
        editingBoxEmoji = box
        editingEmojiPreview = if (box == "Box" || box == "Home") {
            val custom = boxIcons["Box"] ?: boxIcons["Home"]
            if (custom != null && custom.none { it in 'a'..'z' || it in 'A'..'Z' }) custom else ""
        } else {
            val custom = boxIcons[box]
            if (custom != null && custom.none { it in 'a'..'z' || it in 'A'..'Z' }) custom else ""
        }
        _uiState.update { it.copy(emojiKeyboardRequestCount = it.emojiKeyboardRequestCount + 1) }
    }

    fun updateEditingEmojiPreview(box: String, emoji: String) {
        if (editingBoxEmoji == box) {
            val clean = emoji.trim()
            if (clean.none { it in 'a'..'z' || it in 'A'..'Z' }) {
                editingEmojiPreview = clean
                boxIcons = boxIcons + (box to clean)
            }
        }
    }

    fun finalizeBoxEmoji(box: String, emoji: String) {
        val result = com.android.snippets.logic.BoxManager.finalizeBoxEmoji(
            userBoxes = userBoxes,
            boxIcons = boxIcons,
            photos = photos,
            box = box,
            emoji = emoji
        ) ?: run {
            if (box.isBlank() && userBoxes.contains(box)) {
                deleteBox(box)
            }
            editingBoxEmoji = null
            editingEmojiPreview = null
            return
        }

        userBoxes = result.updatedBoxes
        boxIcons = result.updatedIcons
        val finalName = result.finalName
        val oldIndex = result.oldIndex
        if (box != finalName && boxNames.containsKey(box)) {
            val updatedNames = boxNames - box
            boxNames = updatedNames
            saveBoxNames(updatedNames)
        }

        if (finalName == "Box") {
            saveHomeBoxIcon(result.updatedIcons["Box"] ?: emoji.trim())
        } else {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                storageMutex.withLock {
                    try {
                        val existing = collectionRepository.getCollectionByName(box)
                        if (existing != null) {
                            collectionRepository.deleteCollection(existing)
                        }
                        collectionRepository.insertCollection(
                            com.android.snippets.data.CollectionEntity(
                                name = finalName,
                                icon = result.updatedIcons[finalName] ?: emoji.trim(),
                                orderIndex = if (oldIndex != -1) oldIndex else userBoxes.size - 1
                            )
                        )
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }

        if (result.photosChanged) {
            photos = result.updatedPhotos
            savePhotos()
        }

        if (homeCurrentTab == box) {
            homeCurrentTab = finalName
        }

        if (finalName != "Box") {
            saveCollections()
        }
        editingBoxEmoji = null
        editingEmojiPreview = null
    }

    private fun saveHomeBoxIcon(icon: String) {
        pendingHomeBoxIconSaves++
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                userPreferencesRepository.updateHomeBoxIcon(icon)
                BackupManager(getApplication()).dataChanged()
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    pendingHomeBoxIconSaves = (pendingHomeBoxIconSaves - 1).coerceAtLeast(0)
                }
            }
        }
    }

    fun cancelEditingBoxEmoji() {
        val col = editingBoxEmoji
        editingBoxEmoji = null
        editingEmojiPreview = null
        if (col != null && col.isBlank() && userBoxes.contains(col)) {
            deleteBox(col)
        }
    }

    // Multi-Selection State
    var selectedPhotoIds: Set<String>
        get() = _uiState.value.selectedPhotoIds
        private set(value) { _uiState.update { it.copy(selectedPhotoIds = value) } }

    var forceSelectionMode: Boolean
        get() = _uiState.value.forceSelectionMode
        set(value) { _uiState.update { it.copy(forceSelectionMode = value) } }

    val isSelectionMode: Boolean
        get() = _uiState.value.isSelectionMode

    var pendingBoxAssignment: String?
        get() = _uiState.value.pendingBoxAssignment
        private set(value) { _uiState.update { it.copy(pendingBoxAssignment = value) } }

    var pendingBoxRemoval: String?
        get() = _uiState.value.pendingBoxRemoval
        private set(value) { _uiState.update { it.copy(pendingBoxRemoval = value) } }

    fun startBoxAssignment(box: String) {
        _uiState.update {
            it.copy(
                pendingBoxAssignment = box,
                selectedPhotoIds = emptySet(),
                selectionTab = null,
                homeCurrentTab = "Box"
            )
        }
    }

    fun startBoxRemoval(box: String) {
        _uiState.update {
            it.copy(pendingBoxRemoval = box, selectedPhotoIds = emptySet(), selectionTab = null)
        }
    }

    fun confirmBoxAssignment() {
        val box = pendingBoxAssignment ?: return
        if (selectedPhotoIds.isNotEmpty()) {
            val previousPhotos = photos
            val updatedPhotos = com.android.snippets.logic.BoxManager.assignPhotosToBox(
                photos = previousPhotos,
                selectedPhotoIds = selectedPhotoIds,
                box = box,
                userBoxes = userBoxes
            )
            if (updatedPhotos != previousPhotos) {
                photos = updatedPhotos
                savePhotos()

                val boxDisplayName = com.android.snippets.logic.BoxManager.getBoxDisplayName(box, userBoxes, boxNames)
                showSnackbar(
                    message = "Added to $boxDisplayName",
                    actionLabel = "View",
                    onAction = {
                        homeCurrentTab = box
                        navigateHome()
                    }
                )
            }
        }
        _uiState.update {
            it.copy(
                pendingBoxAssignment = null,
                selectedPhotoIds = emptySet(),
                selectionTab = null
            )
        }
        navigateHome()
    }

    fun confirmBoxRemoval() {
        val box = pendingBoxRemoval ?: return
        if (selectedPhotoIds.isNotEmpty()) {
            photos = com.android.snippets.logic.BoxManager.removePhotosFromBox(photos, selectedPhotoIds, box)
            savePhotos()
            
            val boxDisplayName = com.android.snippets.logic.BoxManager.getBoxDisplayName(box, userBoxes, boxNames)
            val message = "Removed from $boxDisplayName"
            showSnackbar(message = message)
        }
        _uiState.update {
            it.copy(
                pendingBoxRemoval = null,
                selectedPhotoIds = emptySet(),
                selectionTab = null,
                homeCurrentTab = box
            )
        }
        navigateHome()
    }

    var showBulkAddToBoxDialog: Boolean
        get() = _uiState.value.showBulkAddToBoxDialog
        set(value) { _uiState.update { it.copy(showBulkAddToBoxDialog = value) } }

    var showBulkDeleteModal: Boolean
        get() = _uiState.value.showBulkDeleteModal
        set(value) { _uiState.update { it.copy(showBulkDeleteModal = value) } }

    var showRequestTileDialog: Boolean
        get() = _uiState.value.showRequestTileDialog
        set(value) { _uiState.update { it.copy(showRequestTileDialog = value) } }

    var snippetSortType: SnippetSortType
        get() = _uiState.value.snippetSortType
        set(value) {
            _uiState.update { current ->
                val allSnippets = com.android.snippets.logic.SnippetManager.extractAllUniqueSnippets(
                    current.photos,
                    value,
                    current.snippetFirstSeenTimes
                )
                current.copy(snippetSortType = value, allUniqueSnippets = allSnippets)
            }
            saveFilterState()
        }

    var isSortAscending: Boolean
        get() = _uiState.value.isSortAscending
        set(value) {
            _uiState.update { it.copy(isSortAscending = value) }
            saveFilterState()
        }

    val currentSearchSortType: PhotoSortType?
        get() = _uiState.value.currentSearchSortType

    var photoSortType: PhotoSortType
        get() = currentSearchSortType ?: _uiState.value.photoSortType
        set(value) {
            _uiState.update { it.copy(photoSortType = value, scrollToTopTrigger = System.currentTimeMillis()) }
            saveFilterState()
        }

    fun sortPhotos(baseList: List<Photo>, sort: PhotoSortType): List<Photo> =
        com.android.snippets.logic.PhotoSearchHelper.sortPhotos(baseList, sort)

    var pendingAddPhotoIntentToken: Long
        get() = _uiState.value.pendingAddPhotoIntentToken
        set(value) { _uiState.update { it.copy(pendingAddPhotoIntentToken = value) } }

    var pendingSearchIntentToken: Long
        get() = _uiState.value.pendingSearchIntentToken
        set(value) { _uiState.update { it.copy(pendingSearchIntentToken = value) } }

    var pendingScrollToPhotoId: String?
        get() = _uiState.value.pendingScrollToPhotoId
        set(value) { _uiState.update { it.copy(pendingScrollToPhotoId = value) } }

    private val storageMutex = Mutex()
    @Volatile
    private var isInitialDataLoaded = false
    @Volatile
    private var isLoadingData = false

    private data class UiPrefsSlice(
        val collectionPhotoSortTypesJson: String,
        val boxOrderJson: String,
        val boxNamesJson: String,
        val homeBoxIcon: String,
        val snippetSortType: String,
        val hasRequestedTileService: Boolean,
        val isSortAscending: Boolean,
        val selectedFilterSnippets: Set<String>,
        val photoSortType: String,
        val profileName: String,
        val profilePhotoUri: String
    )

    private data class DecodedUiPrefsSlice(
        val slice: UiPrefsSlice,
        val sortMap: Map<String, PhotoSortType>,
        val boxOrder: List<String>,
        val boxNames: Map<String, String>
    )

    init {
        viewModelScope.launch {
            var lastSortMapJson: String? = null
            var lastSortMap: Map<String, PhotoSortType> = emptyMap()
            var lastBoxOrderJson: String? = null
            var lastBoxOrder: List<String> = emptyList()
            var lastBoxNamesJson: String? = null
            var lastBoxNames: Map<String, String> = emptyMap()

            userPreferencesRepository.userPreferencesFlow
                .map { userPrefs ->
                    UiPrefsSlice(
                        collectionPhotoSortTypesJson = userPrefs.collectionPhotoSortTypesJson,
                        boxOrderJson = userPrefs.boxOrderJson,
                        boxNamesJson = userPrefs.boxNamesJson,
                        homeBoxIcon = userPrefs.homeBoxIcon,
                        snippetSortType = userPrefs.snippetSortType,
                        hasRequestedTileService = userPrefs.hasRequestedTileService,
                        isSortAscending = userPrefs.isSortAscending,
                        selectedFilterSnippets = userPrefs.selectedFilterSnippets,
                        photoSortType = userPrefs.photoSortType,
                        profileName = userPrefs.profileName,
                        profilePhotoUri = userPrefs.profilePhotoUri
                    )
                }
                .distinctUntilChanged()
                .map { slice ->
                    val sortMap = if (slice.collectionPhotoSortTypesJson == lastSortMapJson) {
                        lastSortMap
                    } else {
                        lastSortMapJson = slice.collectionPhotoSortTypesJson
                        if (slice.collectionPhotoSortTypesJson.isNotBlank() && slice.collectionPhotoSortTypesJson != "{}") {
                            try { json.decodeFromString<Map<String, PhotoSortType>>(slice.collectionPhotoSortTypesJson) } catch (e: Exception) { emptyMap() }
                        } else {
                            emptyMap()
                        }.also { lastSortMap = it }
                    }
                    val decodedBoxOrder = if (slice.boxOrderJson == lastBoxOrderJson) {
                        lastBoxOrder
                    } else {
                        lastBoxOrderJson = slice.boxOrderJson
                        if (slice.boxOrderJson.isNotBlank() && slice.boxOrderJson != "[]") {
                            try { json.decodeFromString<List<String>>(slice.boxOrderJson) } catch (e: Exception) { emptyList() }
                        } else {
                            emptyList()
                        }.also { lastBoxOrder = it }
                    }
                    val decodedBoxNames = if (slice.boxNamesJson == lastBoxNamesJson) {
                        lastBoxNames
                    } else {
                        lastBoxNamesJson = slice.boxNamesJson
                        if (slice.boxNamesJson.isNotBlank() && slice.boxNamesJson != "{}") {
                            try { json.decodeFromString<Map<String, String>>(slice.boxNamesJson) } catch (e: Exception) { emptyMap() }
                        } else {
                            emptyMap()
                        }.also { lastBoxNames = it }
                    }
                    DecodedUiPrefsSlice(slice, sortMap, decodedBoxOrder, decodedBoxNames)
                }
                .flowOn(kotlinx.coroutines.Dispatchers.Default)
                .collect { (slice, sortMap, decodedBoxOrder, decodedBoxNames) ->
                    _uiState.update { current ->
                        val resolvedSnippetSort = try { SnippetSortType.valueOf(slice.snippetSortType) } catch (e: Exception) { SnippetSortType.New }
                        val allSnippets = if (resolvedSnippetSort != current.snippetSortType && current.photos.isNotEmpty()) {
                            com.android.snippets.logic.SnippetManager.extractAllUniqueSnippets(
                                current.photos,
                                resolvedSnippetSort,
                                current.snippetFirstSeenTimes
                            )
                        } else {
                            current.allUniqueSnippets
                        }
                        val updatedBoxIcons = if (
                            pendingHomeBoxIconSaves == 0 &&
                            current.editingBoxEmoji != "Box" &&
                            current.editingBoxEmoji != "Home"
                        ) {
                            val cleanHomeIcon = slice.homeBoxIcon.trim().takeIf {
                                it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' }
                            }
                            if (cleanHomeIcon != null) {
                                (current.boxIcons - "Home") + ("Box" to cleanHomeIcon)
                            } else {
                                current.boxIcons - "Box" - "Home"
                            }
                        } else {
                            current.boxIcons
                        }
                        current.copy(
                            hasRequestedTileService = slice.hasRequestedTileService,
                            snippetSortType = resolvedSnippetSort,
                            isSortAscending = slice.isSortAscending,
                            selectedFilterSnippets = if (current.filteringCategory != null) current.selectedFilterSnippets else slice.selectedFilterSnippets.toList(),
                            photoSortType = try { PhotoSortType.valueOf(slice.photoSortType) } catch (e: Exception) { PhotoSortType.DateNewest },
                            boxPhotoSortTypes = sortMap,
                            boxOrder = decodedBoxOrder,
                            boxNames = if (pendingBoxNameSaves == 0) decodedBoxNames else current.boxNames,
                            boxIcons = updatedBoxIcons,
                            allUniqueSnippets = allSnippets,
                            profileName = slice.profileName,
                            profilePhotoUri = slice.profilePhotoUri
                        )
                    }
                }
        }
        observeRepositoryFlows()
        if (cachedPhotos.isEmpty()) {
            loadAllData()
        } else {
            isInitialDataLoaded = true
        }
    }

    private fun observeRepositoryFlows() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            collectionRepository.allCollectionsFlow.collect { entities ->
                if (!isInitialDataLoaded) return@collect

                val sorted = entities.sortedBy { it.orderIndex }
                val mappedNames = mutableListOf<String>()
                val mappedIcons = mutableMapOf<String, String>()

                sorted.forEach { entity ->
                    if (entity.name == "Favorites" || entity.name == "Box 1") {
                        return@forEach
                    }
                    val match = Regex("^Box (\\d+)$", RegexOption.IGNORE_CASE).find(entity.name)
                    val boxNum = match?.groupValues?.get(1)?.toIntOrNull()
                    if (boxNum != null && boxNum >= 2 && entity.name !in mappedNames) {
                        mappedNames.add(entity.name)
                        entity.icon?.takeIf { it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }?.let { mappedIcons[entity.name] = it }
                    }
                }

                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (userBoxes != mappedNames) {
                        userBoxes = mappedNames
                    }
                    val preservedHomeIcon = boxIcons["Box"]?.takeIf { it.isNotBlank() }
                    var mergedIcons: Map<String, String> = mappedIcons
                    if (preservedHomeIcon != null) {
                        mergedIcons = mergedIcons + ("Box" to preservedHomeIcon)
                    }
                    if (boxIcons != mergedIcons) {
                        boxIcons = mergedIcons
                    }
                }
            }
        }

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            photoRepository.allPhotosFlow.collect { roomPhotos ->
                val isLegacyBox1Migrated = getApplication<Application>()
                    .getSharedPreferences("snippets_prefs", Context.MODE_PRIVATE)
                    .getBoolean("legacy_box1_migrated_v1", false)
                if (!isLegacyBox1Migrated) {
                    return@collect
                }
                val currentBoxes = _uiState.value.userBoxes
                val currentIcons = _uiState.value.boxIcons
                val targetFirstBox = currentBoxes.firstOrNull()
                val iconToBoxMap = currentIcons.filter { (_, v) -> v.isNotBlank() && v.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }
                    .entries.associate { (k, v) -> v to k }

                var needsPhotoUpdate = false
                val healedPhotos = roomPhotos.map { rp ->
                    val cols = rp.collections.toMutableList()
                    var changed = false
                    var isFav = rp.isFavorite
                    if (cols.contains("Favorites")) {
                        cols.remove("Favorites")
                        isFav = true
                        changed = true
                    }
                    if (cols.contains("Box 1")) {
                        cols.remove("Box 1")
                        if (!isFav && targetFirstBox != null && !cols.contains(targetFirstBox)) {
                            cols.add(targetFirstBox)
                        }
                        changed = true
                    }
                    val emojis = cols.filter { it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }
                    if (emojis.isNotEmpty()) {
                        emojis.forEach { em ->
                            cols.remove(em)
                            val b = iconToBoxMap[em] ?: targetFirstBox
                            if (b != null && !cols.contains(b)) cols.add(b)
                        }
                        changed = true
                    }
                    if (changed) {
                        needsPhotoUpdate = true
                        rp.copy(isFavorite = isFav, collections = cols.distinct())
                    } else rp
                }

                if (needsPhotoUpdate) {
                    val changedOnly = healedPhotos.filterIndexed { idx, p -> p != roomPhotos[idx] }
                    if (changedOnly.isNotEmpty()) {
                        try {
                            photoRepository.insertPhotos(changedOnly)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }

                val activePhotos = if (needsPhotoUpdate) healedPhotos else roomPhotos
                lastPersistedPhotosById = activePhotos.associateBy { it.id }
                val current = photos
                if (current.isNotEmpty() && current.size == activePhotos.size) {
                    val currentMap = current.associateBy { it.id }
                    val isIdentical = activePhotos.all { rp ->
                        val p = currentMap[rp.id]
                        p != null && p.date == rp.date && p.snippets == rp.snippets &&
                                p.isFavorite == rp.isFavorite && p.rating == rp.rating &&
                                p.name == rp.name && p.locationName == rp.locationName &&
                                p.collections == rp.collections &&
                                p.isViewed == rp.isViewed && p.lastViewedTime == rp.lastViewedTime &&
                                p.surfacedTime == rp.surfacedTime &&
                                p.widthPx == rp.widthPx && p.heightPx == rp.heightPx &&
                                p.uriString == rp.uriString
                    }
                    if (isIdentical) return@collect
                }

                val processedPhotos = activePhotos.map { p ->
                    val normalizedSnippetsTime = if (p.snippetsAddedTime != 0L) p.snippetsAddedTime else (if (p.snippets.isNotEmpty()) p.date else 0L)
                    if (normalizedSnippetsTime != p.snippetsAddedTime) {
                        p.copy(snippetsAddedTime = normalizedSnippetsTime)
                    } else {
                        p
                    }
                }.sortedByDescending { it.date }

                val rebuiltFirstSeen = rebuildSnippetFirstSeenTimes(processedPhotos)
                val uniqueLocs = com.android.snippets.ui.util.LocationUtils.buildUniqueLocations(processedPhotos)
                val allSnippets = com.android.snippets.logic.SnippetManager.extractAllUniqueSnippets(
                    processedPhotos,
                    _uiState.value.snippetSortType,
                    rebuiltFirstSeen
                )

                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    cachedPhotos = processedPhotos
                    cachedSnippetFirstSeenTimes = rebuiltFirstSeen
                    cachedUniqueLocations = uniqueLocs
                    cachedAllUniqueSnippets = allSnippets
                    if (photos != processedPhotos) {
                        _uiState.update {
                            it.copy(
                                photos = processedPhotos,
                                snippetFirstSeenTimes = rebuiltFirstSeen,
                                allUniqueLocations = uniqueLocs,
                                allUniqueSnippets = allSnippets
                            )
                        }
                    }
                }
            }
        }
    }

    private fun loadAllData() {
        if (isLoadingData) return
        isLoadingData = true
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                loadAllDataInternal()
            } finally {
                isLoadingData = false
            }
        }
    }

    private suspend fun loadAllDataInternal() = kotlinx.coroutines.coroutineScope {
            try {
                DatabasePreloader.preloadIfNecessary(getApplication(), photoRepository, collectionRepository)
            } catch (e: Exception) {
                e.printStackTrace()
            }

            val rawRoomPhotos = try {
                photoRepository.getAllPhotos()
            } catch (e: Exception) {
                e.printStackTrace()
                emptyList()
            }

            val app = getApplication<Application>()
            var workingPhotos = rawRoomPhotos

            // 1. Load collections
            val collectionEntities = try {
                collectionRepository.getAllCollections()
            } catch (e: Exception) {
                e.printStackTrace()
                emptyList()
            }

            var needsMigration = false
            val migratedNames = mutableListOf<String>()
            val migratedIcons = collectionEntities.mapNotNull { it.icon?.let { icon -> it.name to icon } }.toMap().toMutableMap()
            val oldToNewNameMap = mutableMapOf<String, String>()

            val sortedEntities = collectionEntities.sortedBy { it.orderIndex }
            var nextLegacyIdx = 0
            sortedEntities.forEach { entity ->
                val oldName = entity.name
                if (oldName == "Favorites" || oldName == "Box 1") {
                    needsMigration = true
                    return@forEach
                }
                val match = Regex("^Box (\\d+)$", RegexOption.IGNORE_CASE).find(oldName)
                val boxNum = match?.groupValues?.get(1)?.toIntOrNull()
                val expectedName = "Box ${nextLegacyIdx + 2}"
                nextLegacyIdx++
                val newName = if (boxNum != null && boxNum >= 2) {
                    oldName
                } else {
                    needsMigration = true
                    expectedName
                }
                migratedNames.add(newName)
                if (oldName != newName) {
                    oldToNewNameMap[oldName] = newName
                    val existingIcon = entity.icon?.takeIf { it.isNotBlank() } ?: oldName
                    migratedIcons.remove(oldName)
                    migratedIcons[newName] = existingIcon
                }
            }

            val roomCollections = (if (needsMigration) migratedNames else sortedEntities.map { it.name })
                .filter { it != "Box" && it != "Home" && it != "Box 1" && it != "Favorites" }
                .distinct()
                .toMutableList()
            val loadedIcons = (if (needsMigration) migratedIcons else collectionEntities.mapNotNull { it.icon?.let { icon -> it.name to icon } }.toMap()).toMutableMap()
            loadedIcons.remove("Box 1")
            loadedIcons.remove("Favorites")
            loadedIcons.keys.toList().forEach { k ->
                val v = loadedIcons[k] ?: ""
                if (v.any { it in 'a'..'z' || it in 'A'..'Z' }) {
                    loadedIcons[k] = ""
                }
            }
            val currentHomeIcon = _uiState.value.boxIcons["Box"]?.takeIf { it.isNotBlank() }
            if (currentHomeIcon != null) {
                loadedIcons["Box"] = currentHomeIcon
            }

            val sharedPrefs = app.getSharedPreferences("snippets_prefs", Context.MODE_PRIVATE)
            val isLegacyBox1Migrated = sharedPrefs.getBoolean("legacy_box1_migrated_v1", false)
            var migratedLegacyBox1Target: String? = null
            if (!isLegacyBox1Migrated) {
                val currentPrefs = try {
                    userPreferencesRepository.userPreferencesFlow.first()
                } catch (_: Exception) {
                    null
                }
                val legacyBox1Icon = currentPrefs?.box1Icon?.trim()?.takeIf {
                    it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' }
                } ?: ""
                val legacyEntity = collectionEntities.firstOrNull {
                    it.name == "Box 1" || it.name == "Favorites"
                }
                val legacyEntityIcon = legacyEntity?.icon?.trim()?.takeIf {
                    it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' }
                } ?: ""
                val decodedBoxNames = currentPrefs?.boxNamesJson?.takeIf { it.isNotBlank() && it != "{}" }?.let {
                    try { json.decodeFromString<Map<String, String>>(it) } catch (_: Exception) { emptyMap() }
                } ?: emptyMap()
                val decodedBoxOrder = currentPrefs?.boxOrderJson?.takeIf { it.isNotBlank() && it != "[]" }?.let {
                    try { json.decodeFromString<List<String>>(it) } catch (_: Exception) { emptyList() }
                } ?: emptyList()
                val oldBox1CustomName = (decodedBoxNames["Box 1"] ?: decodedBoxNames["Favorites"])
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                val hasLegacyBox1Collection = workingPhotos.any {
                    it.collections.contains("Box 1") || it.collections.contains("Favorites")
                }
                val hasLegacyBox1 = hasLegacyBox1Collection ||
                    legacyEntity != null ||
                    legacyBox1Icon.isNotBlank() ||
                    oldBox1CustomName != null

                if (hasLegacyBox1) {
                    val migratedBoxName = com.android.snippets.logic.BoxManager.generateNextBoxName(roomCollections)
                    migratedLegacyBox1Target = migratedBoxName
                    val resolvedIcon = legacyBox1Icon.ifBlank { legacyEntityIcon }

                    val legacyOrderIdx = decodedBoxOrder.indexOfFirst { it == "Box 1" || it == "Favorites" }
                    val insertIdx = if (legacyOrderIdx >= 0) legacyOrderIdx.coerceAtMost(roomCollections.size) else 0
                    roomCollections.add(insertIdx, migratedBoxName)
                    needsMigration = true

                    if (resolvedIcon.isNotBlank()) {
                        loadedIcons[migratedBoxName] = resolvedIcon
                    }

                    if (oldBox1CustomName != null || decodedBoxNames.containsKey("Box 1") || decodedBoxNames.containsKey("Favorites")) {
                        val updatedNames = decodedBoxNames.toMutableMap()
                        updatedNames.remove("Box 1")
                        updatedNames.remove("Favorites")
                        if (oldBox1CustomName != null) {
                            updatedNames[migratedBoxName] = oldBox1CustomName
                        }
                        try {
                            userPreferencesRepository.updateBoxNamesJson(json.encodeToString(updatedNames))
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }

                    if (decodedBoxOrder.isNotEmpty()) {
                        val updatedOrder = decodedBoxOrder.map {
                            if (it == "Box 1" || it == "Favorites") migratedBoxName else it
                        }.distinct()
                        try {
                            userPreferencesRepository.updateBoxOrderJson(json.encodeToString(updatedOrder))
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }

                    if (!currentPrefs?.box1Icon.isNullOrBlank()) {
                        try {
                            userPreferencesRepository.updateBox1Icon("")
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }

                sharedPrefs.edit().putBoolean("legacy_box1_migrated_v1", true).commit()
            }

            val targetFirstBox = roomCollections.firstOrNull()
            val iconToBoxMap = loadedIcons.filter { (_, v) -> v.isNotBlank() && v.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }
                .entries.associate { (k, v) -> v to k }

            val changedMigratedPhotos = mutableListOf<Photo>()
            workingPhotos = workingPhotos.map { photo ->
                val cols = photo.collections.toMutableList()
                var pChanged = false
                val isFav = photo.isFavorite

                if (migratedLegacyBox1Target != null &&
                    (cols.contains("Box 1") || cols.contains("Favorites"))
                ) {
                    cols.remove("Favorites")
                    cols.remove("Box 1")
                    if (!cols.contains(migratedLegacyBox1Target)) {
                        cols.add(migratedLegacyBox1Target)
                    }
                    pChanged = true
                } else {
                    if (cols.contains("Favorites")) {
                        cols.remove("Favorites")
                        pChanged = true
                    }
                    if (cols.contains("Box 1")) {
                        cols.remove("Box 1")
                        if (!isFav && targetFirstBox != null && !cols.contains(targetFirstBox)) {
                            cols.add(targetFirstBox)
                        }
                        pChanged = true
                    }
                }
                oldToNewNameMap.forEach { (oldName, newName) ->
                    if (cols.contains(oldName)) {
                        cols.remove(oldName)
                        if (!cols.contains(newName)) cols.add(newName)
                        pChanged = true
                    }
                }
                val emojis = cols.filter { it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }
                if (emojis.isNotEmpty()) {
                    emojis.forEach { em ->
                        cols.remove(em)
                        val b = iconToBoxMap[em] ?: targetFirstBox
                        if (b != null && !cols.contains(b)) cols.add(b)
                    }
                    pChanged = true
                }

                if (pChanged) {
                    photo.copy(isFavorite = isFav, collections = cols.distinct()).also { changedMigratedPhotos.add(it) }
                } else photo
            }

            if (changedMigratedPhotos.isNotEmpty()) {
                try {
                    photoRepository.insertPhotos(changedMigratedPhotos)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            if (needsMigration) {
                try {
                    storageMutex.withLock {
                        val distinctCollections = roomCollections.distinct()
                        collectionRepository.deleteAllCollections()
                        if (distinctCollections.isNotEmpty()) {
                            collectionRepository.insertCollections(
                                distinctCollections.mapIndexed { idx, name ->
                                    com.android.snippets.data.CollectionEntity(
                                        name = name,
                                        icon = loadedIcons[name] ?: "",
                                        orderIndex = idx
                                    )
                                }
                            )
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // 2. Sort and process photos
            val processedPhotos = workingPhotos.map { p ->
                if (p.snippetsAddedTime == 0L && p.snippets.isNotEmpty()) {
                    p.copy(snippetsAddedTime = p.date)
                } else p
            }.sortedByDescending { it.date }

            val loadedFirstSeen = try {
                val currentPrefs = userPreferencesRepository.userPreferencesFlow.first()
                if (currentPrefs.snippetFirstSeenJson.isNotBlank() && currentPrefs.snippetFirstSeenJson != "{}") {
                    json.decodeFromString<Map<String, Long>>(currentPrefs.snippetFirstSeenJson)
                } else emptyMap()
            } catch (e: Exception) {
                e.printStackTrace()
                emptyMap()
            }

            val rebuiltFirstSeen = rebuildSnippetFirstSeenTimes(processedPhotos)
            val mergedFirstSeen = rebuiltFirstSeen.mapValues { (snippet, rebuiltTime) ->
                loadedFirstSeen[snippet] ?: rebuiltTime
            }
            val uniqueLocs = com.android.snippets.ui.util.LocationUtils.buildUniqueLocations(processedPhotos)
            val allSnippets = com.android.snippets.logic.SnippetManager.extractAllUniqueSnippets(
                processedPhotos,
                _uiState.value.snippetSortType,
                mergedFirstSeen
            )

            // Clean up any filter snippets that no longer exist in any photo (prevents stuck empty state)
            val allExistingSnippets = processedPhotos.flatMap { it.snippets }.toSet()
            val validFilters = selectedFilterSnippets.filter { filter ->
                allExistingSnippets.any { it.equals(filter, ignoreCase = true) }
            }
            if (validFilters.size != selectedFilterSnippets.size) {
                selectedFilterSnippets = validFilters
                saveFilterState()
            }

            if (mergedFirstSeen != loadedFirstSeen) {
                saveSnippetFirstSeenTimes()
            }

            lastPersistedPhotosById = processedPhotos.associateBy { it.id }
            cachedPhotos = processedPhotos
            cachedSnippetFirstSeenTimes = mergedFirstSeen
            cachedUniqueLocations = uniqueLocs
            cachedAllUniqueSnippets = allSnippets

            // 3. Surface UI immediately without artificial startup delay
            isInitialDataLoaded = true
            _uiState.update {
                it.copy(
                    photos = processedPhotos,
                    userBoxes = roomCollections.distinct(),
                    boxIcons = loadedIcons,
                    snippetFirstSeenTimes = mergedFirstSeen,
                    allUniqueLocations = uniqueLocs,
                    allUniqueSnippets = allSnippets,
                    isInitialLoading = false
                )
            }

            // 4. Warm image caches, reconcile memories/notifications, and run background healing non-blockingly
            launch {
                preloadPhotoImages(processedPhotos.take(PRELOAD_PHOTO_COUNT))
            }
            launch {
                healAndResolvePhotosInBackground(app, processedPhotos)
            }
    }

    private suspend fun healAndResolvePhotosInBackground(app: Application, basePhotos: List<Photo>) {
        if (basePhotos.isEmpty()) return

        val (fileHealedPhotos, fileHealingNeeded) = com.android.snippets.logic.PhotoStorageManager.healFileUris(app, basePhotos)
        val (contentHealedPhotos, contentHealingNeeded) = com.android.snippets.logic.PhotoStorageManager.healContentUris(app, fileHealedPhotos)
        val (dimensionHealedPhotos, dimensionsHealingNeeded) = com.android.snippets.logic.PhotoStorageManager.backfillMissingDimensions(app, contentHealedPhotos)

        val healedList = dimensionHealedPhotos
        val dbNeedsUpdate = fileHealingNeeded || contentHealingNeeded || dimensionsHealingNeeded

        if (!dbNeedsUpdate) return

        val baseMap = basePhotos.associateBy { it.id }
        val changedById = healedList
            .filter { p -> baseMap[p.id] != p }
            .associateBy { it.id }
        if (changedById.isEmpty()) return

        storageMutex.withLock {
            try {
                // Merge healing fields onto latest in-memory/DB state so concurrent user edits are never overwritten
                val currentSnapshot = photos
                val latestList = currentSnapshot.map { current ->
                    val healed = changedById[current.id] ?: return@map current
                    current.copy(
                        uriString = if (healed.uriString != baseMap[current.id]?.uriString) healed.uriString else current.uriString,
                        widthPx = if (current.widthPx <= 0 && healed.widthPx > 0) healed.widthPx else current.widthPx,
                        heightPx = if (current.heightPx <= 0 && healed.heightPx > 0) healed.heightPx else current.heightPx,
                        locationName = if (current.locationName.isNullOrBlank() && !healed.locationName.isNullOrBlank()) healed.locationName else current.locationName
                    )
                }
                val latestChanged = latestList.filterIndexed { i, p -> p != currentSnapshot[i] }
                if (latestChanged.isNotEmpty()) {
                    photoRepository.insertPhotos(latestChanged)
                    lastPersistedPhotosById = lastPersistedPhotosById + latestChanged.associateBy { it.id }
                    setPhotosInternal(latestList, recomputeDerived = true)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private suspend fun preloadPhotoImages(photosToPreload: List<Photo>) = coroutineScope {
        if (photosToPreload.isEmpty()) return@coroutineScope

        val app = getApplication<Application>()
        val loader = app.imageLoader
        val dispatcher = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(4)

        photosToPreload.map { photo ->
            async(dispatcher) {
                try {
                    val cardCacheKey = "${photo.uriString}_card"
                    val request = ImageRequest.Builder(app)
                        .data(photo.uriString)
                        .size(Size(CARD_PRELOAD_MAX_PX, CARD_PRELOAD_MAX_PX))
                        .precision(Precision.INEXACT)
                        .crossfade(false)
                        .memoryCacheKey(cardCacheKey)
                        .placeholderMemoryCacheKey(cardCacheKey)
                        .build()
                    loader.execute(request)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }.awaitAll()
    }

    private fun saveFilterState() {
        viewModelScope.launch {
            userPreferencesRepository.updateFilterState(
                snippetSortType = snippetSortType.name,
                isSortAscending = isSortAscending,
                selectedFilterSnippets = selectedFilterSnippets.toSet(),
                displayMode = "Day",
                collectionDisplayModesJson = "{}",
                photoSortType = _uiState.value.photoSortType.name,
                collectionPhotoSortTypesJson = json.encodeToString(_uiState.value.boxPhotoSortTypes)
            )
        }
    }

    private fun Photo.isLiveShotEligible(): Boolean =
        isPublic && !name.isNullOrBlank() && snippets.isNotEmpty()

    private fun syncRemoteShot(previous: Photo?, updated: Photo) {
        val wasLive = previous?.isLiveShotEligible() == true
        val isLive = updated.isLiveShotEligible()
        if (!wasLive && !isLive) return
        if (wasLive && isLive &&
            previous?.uriString == updated.uriString &&
            previous.name == updated.name &&
            previous.snippets == updated.snippets &&
            previous.collections == updated.collections &&
            previous.date == updated.date &&
            previous.widthPx == updated.widthPx &&
            previous.heightPx == updated.heightPx &&
            previous.locationName == updated.locationName &&
            previous.rating == updated.rating
        ) {
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (isLive) {
                remoteShotsRepository.publishShot(updated)
            } else {
                remoteShotsRepository.unpublishShot(updated.id)
            }
        }
    }

    private fun deleteRemoteShot(photo: Photo) {
        if (!photo.isLiveShotEligible()) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            remoteShotsRepository.unpublishShot(photo.id)
        }
    }

    private var lastSavePhotosJob: kotlinx.coroutines.Job? = null

    private fun savePhotos(): kotlinx.coroutines.Job {
        val snapshot = photos // Capture on main thread immediately — avoids race if photos mutates before IO runs
        val job = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                storageMutex.withLock {
                    try {
                        val previousById = lastPersistedPhotosById.ifEmpty {
                            photoRepository.getAllPhotos().associateBy { it.id }
                        }
                        val currentIds = snapshot.map { it.id }.toSet()
                        val deletedEntities = previousById.values.filter { it.id !in currentIds }
                        if (deletedEntities.isNotEmpty()) {
                            photoRepository.deletePhotos(deletedEntities)
                            deletedEntities.forEach { deleteRemoteShot(it) }
                        }

                        val changedPhotos = snapshot.filter { previousById[it.id] != it }
                        val mergedChanged = changedPhotos.map { p ->
                            val dbPhoto = if (p.id in previousById) photoRepository.getPhotoById(p.id) else null
                            if (dbPhoto != null && dbPhoto.isViewed && (!p.isViewed || dbPhoto.lastViewedTime > p.lastViewedTime)) {
                                p.copy(isViewed = true, lastViewedTime = dbPhoto.lastViewedTime)
                            } else {
                                p
                            }
                        }
                        if (mergedChanged.isNotEmpty()) {
                            photoRepository.insertPhotos(mergedChanged)
                            mergedChanged.forEach { updated ->
                                syncRemoteShot(previous = previousById[updated.id], updated = updated)
                            }
                        }

                        val mergedById = mergedChanged.associateBy { it.id }
                        val finalSnapshot = if (mergedById.any { (id, m) -> m != changedPhotos.find { it.id == id } }) {
                            snapshot.map { mergedById[it.id] ?: it }
                        } else {
                            snapshot
                        }
                        lastPersistedPhotosById = finalSnapshot.associateBy { it.id }

                        if (finalSnapshot !== snapshot) {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                setPhotosInternal(finalSnapshot, recomputeDerived = false)
                            }
                        }
                        if (deletedEntities.isNotEmpty() || mergedChanged.isNotEmpty()) {
                            BackupManager(getApplication()).dataChanged()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
        lastSavePhotosJob = job
        return job
    }

    private fun saveCollections() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            storageMutex.withLock {
                try {
                    val currentCols = collectionRepository.getAllCollections()
                    val validBoxes = userBoxes.filter { it != "Box" && it != "Home" && it != "Box 1" && it != "Favorites" }
                    val userColSet = validBoxes.toSet()
                    val deletedCols = currentCols.filter { it.name !in userColSet }
                    if (deletedCols.isNotEmpty()) {
                        deletedCols.forEach { collectionRepository.deleteCollection(it) }
                    }
                    collectionRepository.insertCollections(
                        validBoxes.mapIndexed { idx, name ->
                            val existing = currentCols.find { it.name == name }
                            com.android.snippets.data.CollectionEntity(
                                name = name,
                                icon = boxIcons[name] ?: existing?.icon,
                                orderIndex = idx,
                                isPinned = existing?.isPinned ?: false
                            )
                        }
                    )
                    BackupManager(getApplication()).dataChanged()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }










    fun addPhotos(
        uris: List<Uri>,
        isFavorite: Boolean = false,
        locationName: String? = null,
        collection: String? = null
    ) {
        if (uris.isEmpty()) return
        isAddingPhotos = true
        val cleanLocationName = locationName?.trim()?.takeIf { it.isNotBlank() }

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val app = getApplication<Application>()
                val currentPhotosList = photos
                val wasEmpty = currentPhotosList.isEmpty()
                val photosByDate = currentPhotosList.groupBy { it.date }
                val importDispatcher = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(4)

                val outcomes = coroutineScope {
                    uris.map { uri ->
                        async(importDispatcher) {
                            val captureDate = com.android.snippets.logic.PhotoStorageManager.extractCaptureDate(app, uri)
                            val segment = uri.lastPathSegment ?: "___"
                            val duplicate = photosByDate[captureDate]?.firstOrNull { it.uriString.contains(segment) }

                            if (duplicate != null) {
                                val healedUri = if (duplicate.uriString.startsWith("content://")) {
                                    com.android.snippets.logic.PhotoStorageManager.saveToInternalStorage(app, uri)
                                } else null

                                var updatedPhoto = duplicate
                                if (isFavorite && !duplicate.isFavorite) {
                                    updatedPhoto = updatedPhoto.copy(isFavorite = true)
                                }
                                if (collection != null && com.android.snippets.logic.BoxManager.canAddPhotoToBox(duplicate, collection, userBoxes)) {
                                    updatedPhoto = updatedPhoto.copy(collections = duplicate.collections + collection)
                                }
                                if (healedUri != null) {
                                    val (newW, newH) = com.android.snippets.logic.PhotoStorageManager.extractImageDimensions(app, Uri.parse(healedUri))
                                    updatedPhoto = updatedPhoto.copy(
                                        uriString = healedUri,
                                        widthPx = newW,
                                        heightPx = newH
                                    )
                                }
                                if (!cleanLocationName.isNullOrBlank() && updatedPhoto.locationName.isNullOrBlank()) {
                                    updatedPhoto = updatedPhoto.copy(
                                        locationName = cleanLocationName
                                    )
                                }
                                if (updatedPhoto != duplicate) {
                                    ImportOutcome.UpdatedDuplicate(updatedPhoto)
                                } else {
                                    ImportOutcome.UnchangedDuplicate(duplicate.id)
                                }
                            } else {
                                val internalUri = com.android.snippets.logic.PhotoStorageManager.saveToInternalStorage(app, uri) ?: uri.toString()
                                val (widthPx, heightPx) = com.android.snippets.logic.PhotoStorageManager.extractImageDimensions(app, Uri.parse(internalUri))
                                val newPhoto = Photo(
                                    uriString = internalUri,
                                    date = captureDate,
                                    snippets = emptyList(),
                                    snippetsAddedTime = 0L,
                                    collections = if (collection != null) listOf(collection) else emptyList(),
                                    isFavorite = isFavorite,
                                    isLibraryUpload = true,
                                    widthPx = widthPx,
                                    heightPx = heightPx,
                                    locationName = cleanLocationName,
                                    rating = 0
                                )
                                ImportOutcome.NewPhoto(newPhoto)
                            }
                        }
                    }.awaitAll()
                }

                val newPhotosList = mutableListOf<Photo>()
                val updatedDuplicatesById = mutableMapOf<String, Photo>()
                var singleDetailToOpen: String? = null

                outcomes.forEach { outcome ->
                    when (outcome) {
                        is ImportOutcome.NewPhoto -> {
                            newPhotosList.add(outcome.photo)
                            if (uris.size == 1) singleDetailToOpen = outcome.photo.id
                        }
                        is ImportOutcome.UpdatedDuplicate -> {
                            updatedDuplicatesById[outcome.photo.id] = outcome.photo
                            if (uris.size == 1) singleDetailToOpen = outcome.photo.id
                        }
                        is ImportOutcome.UnchangedDuplicate -> {
                            if (uris.size == 1) singleDetailToOpen = outcome.id
                        }
                    }
                }

                val mergedExisting = if (updatedDuplicatesById.isEmpty()) {
                    currentPhotosList
                } else {
                    currentPhotosList.map { updatedDuplicatesById[it.id] ?: it }
                }
                val finalPhotos = (newPhotosList + mergedExisting).sortedByDescending { it.date }

                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    photos = finalPhotos
                    savePhotos()

                    if (uris.size == 1 && !cleanLocationName.isNullOrBlank() && singleDetailToOpen != null) {
                        openDetail(singleDetailToOpen, tab = collection ?: "Box")
                    } else if (newPhotosList.isNotEmpty() && uris.size > 1) {
                        showSnackbar("${newPhotosList.size} photos added")
                    }
                }

                preloadPhotoImages(newPhotosList.take(8))
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    isAddingPhotos = false
                    if (wasEmpty && newPhotosList.isNotEmpty() && !_uiState.value.hasRequestedTileService) {
                        showRequestTileDialog = true
                    }
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    isAddingPhotos = false
                }
            }
        }
    }

    fun addPhotosToHome(uris: List<Uri>, locationName: String? = null) {
        addPhotos(uris = uris, locationName = locationName)
    }

    fun addPhotosToBox(uris: List<Uri>, box: String, locationName: String? = null) {
        addPhotos(uris = uris, collection = box, locationName = locationName)
    }

    fun deleteBox(box: String) {
        if (box == "Box" || box == "Home" || !userBoxes.contains(box)) return

        val result = com.android.snippets.logic.BoxManager.deleteBox(
            userBoxes = userBoxes,
            boxIcons = boxIcons,
            photos = photos,
            selectedFilterSnippets = selectedFilterSnippets,
            box = box
        )

        userBoxes = result.updatedBoxes
        boxIcons = result.updatedIcons
        if (boxNames.containsKey(box)) {
            val updatedNames = boxNames - box
            boxNames = updatedNames
            saveBoxNames(updatedNames)
        }
        val currentOrder = _uiState.value.boxOrder
        if (currentOrder.isNotEmpty()) {
            val updatedOrder = currentOrder.filter { it != box }
            _uiState.update { it.copy(boxPhotoSortTypes = it.boxPhotoSortTypes - box, boxOrder = updatedOrder) }
            saveBoxOrder(updatedOrder)
        } else {
            _uiState.update { it.copy(boxPhotoSortTypes = it.boxPhotoSortTypes - box) }
        }
        
        saveCollections()

        if (result.photosChanged) {
            photos = result.updatedPhotos
            savePhotos()
        }

        if (result.filtersChanged) {
            selectedFilterSnippets = result.updatedFilters
            scrollToTop()
            saveFilterState()
        }

        if (pendingBoxAssignment == box) {
            pendingBoxAssignment = null
        }
        if (editingBoxEmoji == box) {
            cancelEditingBoxEmoji()
        }
        if (homeCurrentTab == box) {
            homeCurrentTab = "Box"
        }
    }

    fun dismissRequestTileDialog() {
        showRequestTileDialog = false
        markTileServiceRequested()
    }

    fun confirmRequestTileDialog(context: Context) {
        showRequestTileDialog = false
        markTileServiceRequested()
        requestTileService(context)
    }

    fun markTileServiceRequested() {
        viewModelScope.launch {
            userPreferencesRepository.updateHasRequestedTileService(true)
        }
    }

    fun requestTileService(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val statusBarManager = context.getSystemService(StatusBarManager::class.java)
            val componentName = ComponentName(context, AddPhotoTileService::class.java)
            val icon = Icon.createWithResource(context, R.drawable.ic_qs_add_photo)
            val label = context.getString(R.string.tile_add_photos)
            val executor = ContextCompat.getMainExecutor(context)
            try {
                statusBarManager?.requestAddTileService(
                    componentName,
                    label,
                    icon,
                    executor
                ) { result ->
                    when (result) {
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> {
                            showSnackbar(context.getString(R.string.tile_added_success))
                        }
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> {
                            showSnackbar(context.getString(R.string.tile_already_added))
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        } else {
            showSnackbar(context.getString(R.string.tile_add_manual_instruction))
        }
    }

    fun updateSnippets(photoId: String, text: String) {
        val result = com.android.snippets.logic.SnippetManager.updateSnippets(
            photos = photos,
            snippetFirstSeenTimes = snippetFirstSeenTimes,
            photoId = photoId,
            text = text
        ) ?: run {
            val targetPhoto = photos.find { it.id == photoId }
            if (targetPhoto != null && targetPhoto.snippets.size >= com.android.snippets.logic.SnippetManager.MAX_SNIPPETS_PER_PHOTO) {
                android.widget.Toast.makeText(getApplication(), "Maximum 6 snippets per photo", android.widget.Toast.LENGTH_SHORT).show()
            }
            return
        }

        if (result.updatedFirstSeen != snippetFirstSeenTimes) {
            snippetFirstSeenTimes = result.updatedFirstSeen
            saveSnippetFirstSeenTimes()
        }

        photos = result.updatedPhotos
        savePhotos()

        if (result.isFirstTimeAdded && result.wasAppEmptyBefore) {
            showSnackbar("You just created your first snippet! A new shot will be created soon.")
        }
    }

    fun removeSnippet(photoId: String, snippet: String) {
        val result = com.android.snippets.logic.SnippetManager.removeSnippet(
            photos = photos,
            snippetFirstSeenTimes = snippetFirstSeenTimes,
            selectedFilterSnippets = selectedFilterSnippets,
            photoId = photoId,
            snippet = snippet
        )

        photos = result.updatedPhotos
        savePhotos()

        if (result.updatedFirstSeen != snippetFirstSeenTimes) {
            snippetFirstSeenTimes = result.updatedFirstSeen
            saveSnippetFirstSeenTimes()
        }

        if (result.filtersChanged) {
            selectedFilterSnippets = result.updatedFilterSnippets
            scrollToTop()
            saveFilterState()
        }
    }

    fun deleteSnippetGlobally(snippet: String) {
        val result = com.android.snippets.logic.SnippetManager.deleteSnippetGlobally(
            photos = photos,
            snippetFirstSeenTimes = snippetFirstSeenTimes,
            snippet = snippet
        )

        photos = result.updatedPhotos
        savePhotos()

        snippetFirstSeenTimes = result.updatedFirstSeen
        saveSnippetFirstSeenTimes()

        if (selectedFilterSnippets.any { it.equals(snippet, ignoreCase = true) }) {
            selectedFilterSnippets = selectedFilterSnippets.filter { !it.equals(snippet, ignoreCase = true) }
            scrollToTop()
            saveFilterState()
        }
    }

    fun deleteLocationNameGlobally(locationName: String) {
        val target = locationName.trim()
        if (target.isEmpty()) return
        var changed = false
        val updatedPhotos = photos.map { photo ->
            if (photo.locationName?.trim()?.equals(target, ignoreCase = true) == true) {
                changed = true
                photo.copy(locationName = null)
            } else {
                photo
            }
        }
        if (!changed) return
        photos = updatedPhotos
        savePhotos()
    }

    fun deletePhotoNameGlobally(photoName: String) {
        val target = photoName.trim()
        if (target.isEmpty()) return
        var changed = false
        val updatedPhotos = photos.map { photo ->
            if (photo.name?.trim()?.equals(target, ignoreCase = true) == true) {
                changed = true
                photo.copy(name = null)
            } else {
                photo
            }
        }
        if (!changed) return
        photos = updatedPhotos
        savePhotos()
    }

    fun updatePhotoDetails(
        photoId: String,
        name: String?,
        locationName: String?,
        rating: Int,
        snippets: List<String>? = null
    ) {
        val trimmedName = name?.trim()?.takeIf { it.isNotBlank() }?.take(25)
        val trimmedLocationName = locationName?.trim()?.takeIf { it.isNotBlank() }
        val coercedRating = rating.coerceIn(0, 5)

        updateSinglePhoto(photoId) {
            val nextSnippets = snippets ?: it.snippets
            val becameWithSnippet = it.snippets.isEmpty() && nextSnippets.isNotEmpty()
            it.copy(
                name = trimmedName,
                locationName = trimmedLocationName,
                rating = coercedRating,
                snippets = nextSnippets,
                isPublic = if (becameWithSnippet) true else it.isPublic
            )
        }
        setPhotosInternal(photos, recomputeDerived = true)
    }

    fun setPhotoPublic(photoId: String, isPublic: Boolean) {
        updateSinglePhoto(photoId) {
            it.copy(isPublic = isPublic)
        }
    }

    fun replacePhotoImage(photoId: String, newUri: Uri) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val app = getApplication<Application>()
            val existing = _uiState.value.photos.find { it.id == photoId } ?: return@launch
            val internalUri = com.android.snippets.logic.PhotoStorageManager.saveToInternalStorage(app, newUri)
                ?: return@launch
            val (widthPx, heightPx) = com.android.snippets.logic.PhotoStorageManager.extractImageDimensions(
                app,
                Uri.parse(internalUri)
            )
            val oldUri = existing.uriString
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                updateSinglePhoto(photoId) {
                    it.copy(
                        uriString = internalUri,
                        widthPx = widthPx,
                        heightPx = heightPx
                    )
                }
            }
            if (oldUri != internalUri) {
                com.android.snippets.logic.PhotoStorageManager.deletePhotoFile(oldUri)
            }
        }
    }

    fun deletePhoto(photoId: String, unpublish: Boolean = true) {
        val deletedPhoto = photos.find { it.id == photoId }
        deletedPhoto?.let { com.android.snippets.logic.PhotoStorageManager.deletePhotoFile(it.uriString) }
        photos = photos.filter { it.id != photoId }
        savePhotos()
        closeDetail()

        deletedPhoto?.snippets?.forEach { snippet ->
            if (photos.none { photo -> photo.snippets.contains(snippet) }) {
                snippetFirstSeenTimes = snippetFirstSeenTimes - snippet
                saveSnippetFirstSeenTimes()
                if (selectedFilterSnippets.any { it.equals(snippet, ignoreCase = true) }) {
                    selectedFilterSnippets = selectedFilterSnippets.filter { !it.equals(snippet, ignoreCase = true) }
                    scrollToTop()
                    saveFilterState()
                }
            }
        }
    }

    // --- Bulk Actions ---
    
    fun toggleSelection(photoId: String, tab: String? = null) {
        val currentState = _uiState.value
        val targetBox = currentState.pendingBoxAssignment
        if (targetBox != null && !currentState.selectedPhotoIds.contains(photoId)) {
            val photo = currentState.photos.find { it.id == photoId }
            if (photo != null && !com.android.snippets.logic.BoxManager.canAddPhotoToBox(photo, targetBox, currentState.userBoxes)) {
                val activeBoxes = com.android.snippets.logic.BoxManager.activeBoxMembership(photo, currentState.userBoxes)
                val message = if (targetBox in activeBoxes) {
                    val boxDisplayName = com.android.snippets.logic.BoxManager.getBoxDisplayName(
                        targetBox,
                        currentState.userBoxes,
                        currentState.boxNames
                    )
                    "Already in $boxDisplayName"
                } else {
                    if (activeBoxes.isNotEmpty()) {
                        val existingNames = activeBoxes.joinToString(", ") {
                            com.android.snippets.logic.BoxManager.getBoxDisplayName(
                                it,
                                currentState.userBoxes,
                                currentState.boxNames
                            )
                        }
                        "Already in $existingNames (max 3 boxes)"
                    } else {
                        "Photos can only be in 3 boxes"
                    }
                }
                showSnackbar(message)
                return
            }
        }

        _uiState.update { state ->
            val isSameTab = tab == null || state.selectionTab == null || state.selectionTab == tab
            val baseSelection = if (isSameTab) state.selectedPhotoIds else emptySet()
            val newSelection = if (baseSelection.contains(photoId)) {
                baseSelection - photoId
            } else {
                baseSelection + photoId
            }
            state.copy(
                selectedPhotoIds = newSelection,
                selectionTab = if (newSelection.isEmpty()) null else (tab ?: state.selectionTab)
            )
        }
    }

    fun clearSelection() {
        val returnCollection = pendingBoxAssignment
        _uiState.update {
            it.copy(
                selectedPhotoIds = emptySet(),
                selectionTab = null,
                pendingBoxAssignment = null,
                pendingBoxRemoval = null,
                forceSelectionMode = false,
                searchQuery = "",
                homeCurrentTab = returnCollection ?: it.homeCurrentTab
            )
        }
    }

    fun deleteSelectedPhotos(unpublish: Boolean = true) {
        isBusy = true
        photos.filter { selectedPhotoIds.contains(it.id) }.forEach { photo ->
            com.android.snippets.logic.PhotoStorageManager.deletePhotoFile(photo.uriString)
        }
        photos = photos.filter { !selectedPhotoIds.contains(it.id) }
        savePhotos()
        clearSelection()
        isBusy = false
    }

    fun bulkAddSnippet(photoIds: Set<String>, text: String) {
        val result = com.android.snippets.logic.SnippetManager.bulkAddSnippet(
            photos = photos,
            snippetFirstSeenTimes = snippetFirstSeenTimes,
            photoIds = photoIds,
            text = text
        ) ?: return

        if (result.updatedFirstSeen != snippetFirstSeenTimes) {
            snippetFirstSeenTimes = result.updatedFirstSeen
            saveSnippetFirstSeenTimes()
        }

        photos = result.updatedPhotos
        savePhotos()

        val trimmedText = text.trim()
        if (result.skippedCount > 0) {
            showSnackbar("Added '$trimmedText' to selected photos (${result.skippedCount} skipped because they reached the limit of 6 snippets)")
        } else {
            showSnackbar("Added '$trimmedText' to ${result.addedCount} photos")
        }
        clearSelection()
    }

    fun bulkRemoveSnippet(photoIds: Set<String>, snippet: String) {
        val result = com.android.snippets.logic.SnippetManager.bulkRemoveSnippet(
            photos = photos,
            snippetFirstSeenTimes = snippetFirstSeenTimes,
            selectedFilterSnippets = selectedFilterSnippets,
            photoIds = photoIds,
            snippet = snippet
        ) ?: return

        photos = result.updatedPhotos
        savePhotos()

        if (result.updatedFirstSeen != snippetFirstSeenTimes) {
            snippetFirstSeenTimes = result.updatedFirstSeen
            saveSnippetFirstSeenTimes()
        }

        if (result.filtersChanged) {
            selectedFilterSnippets = result.updatedFilterSnippets
            scrollToTop()
            saveFilterState()
        }

        showSnackbar("Removed '${snippet.trim()}' from selected photos")
        clearSelection()
    }

    fun bulkClearSnippets(photoIds: Set<String>) {
        if (photoIds.isEmpty()) return

        val result = com.android.snippets.logic.SnippetManager.bulkClearSnippets(photos, photoIds)
        photos = result.updatedPhotos
        savePhotos()

        snippetFirstSeenTimes = snippetFirstSeenTimes.filterKeys { it in result.remainingSnippets }
        saveSnippetFirstSeenTimes()

        val previousFilterSize = selectedFilterSnippets.size
        selectedFilterSnippets = selectedFilterSnippets.filter { it in result.remainingSnippets }
        if (selectedFilterSnippets.size != previousFilterSize) {
            scrollToTop()
        }
        saveFilterState()

        showSnackbar("Cleared all snippets from selected photos")
        clearSelection()
    }



    fun downloadPhotoCard(photo: Photo, isDark: Boolean, bgColor: Int) {
        _uiState.update {
            it.copy(pendingExportRequest = PendingExportRequest.SavePhoto(photo, isDark, bgColor))
        }
    }

    fun sharePhotoCard(photo: Photo, isDark: Boolean, bgColor: Int) {
        _uiState.update {
            it.copy(pendingExportRequest = PendingExportRequest.SharePhoto(photo, isDark, bgColor))
        }
    }

    fun shareSelectedPhotos() {
        if (selectedPhotoIds.isEmpty()) return
        _uiState.update { it.copy(pendingExportRequest = PendingExportRequest.ShareSelected) }
    }

    fun dismissExportDialog() {
        _uiState.update { it.copy(pendingExportRequest = null) }
    }

    fun confirmExport(context: Context, format: com.android.snippets.ui.util.ExportFormat) {
        val request = _uiState.value.pendingExportRequest ?: return
        _uiState.update { it.copy(pendingExportRequest = null) }

        viewModelScope.launch {
            if (format == com.android.snippets.ui.util.ExportFormat.MP4) {
                isBusy = true
            }
            try {
                when (request) {
                    is PendingExportRequest.SavePhoto -> {
                        val pureSnippets = getPureSnippets(request.photo)
                        PhotoCardExporter.downloadPhotoCard(
                            context = context,
                            photo = request.photo,
                            pureSnippets = pureSnippets,
                            isDark = request.isDark,
                            bgColor = request.bgColor,
                            format = format
                        )
                    }
                    is PendingExportRequest.SharePhoto -> {
                        val pureSnippets = getPureSnippets(request.photo)
                        PhotoCardExporter.sharePhotoCard(
                            context = context,
                            photo = request.photo,
                            pureSnippets = pureSnippets,
                            isDark = request.isDark,
                            bgColor = request.bgColor,
                            format = format
                        )
                    }
                    is PendingExportRequest.ShareSelected -> {
                        val prefs = userPreferencesRepository.userPreferencesFlow.first()
                        val isDarkTheme = when (prefs.themePreference.uppercase()) {
                            "LIGHT" -> false
                            "DARK" -> true
                            else -> (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
                        }
                        val photosToShare = selectedPhotoIds.mapNotNull { photoId ->
                            photos.find { it.id == photoId }?.let { it to getPureSnippets(it) }
                        }
                        if (PhotoCardExporter.shareMultipleCards(context, photosToShare, isDarkTheme, format)) {
                            clearSelection()
                        }
                    }
                }
            } finally {
                if (format == com.android.snippets.ui.util.ExportFormat.MP4) {
                    isBusy = false
                }
            }
        }
    }
    fun openDetail(id: String, tab: String? = null) {
        _uiState.update {
            it.copy(
                activePhotoId = id,
                activePhotoTab = tab,
                homeCurrentTab = tab ?: it.homeCurrentTab
            )
        }
    }

    fun closeDetail() {
        _uiState.update { it.copy(activePhotoId = null, activePhotoTab = null) }
    }

    fun navigateHome() {
        searchQuery = ""
        val hadFilters = selectedFilterSnippets.isNotEmpty()
        selectedFilterSnippets = emptyList()
        if (hadFilters) {
            requestScrollToTop()
        }
        activePhotoId = null
        clearSelection()
    }

    fun containsEmoji(s: String): Boolean = SnippetStyleHelper.containsEmoji(s)

    fun containsEmoticon(s: String): Boolean = SnippetStyleHelper.containsEmoticon(s)

    val allUniqueSnippets: List<String>
        get() = _uiState.value.allUniqueSnippets

    val allUniqueLocations: List<String>
        get() = _uiState.value.allUniqueLocations

    fun getPureSnippets(photo: Photo): List<String> {
        return photo.snippets.filterNot { snippet -> 
            userBoxes.any { it.equals(snippet, ignoreCase = true) } 
        }
    }

    fun getBoxIcon(box: String): Any =
        com.android.snippets.logic.BoxManager.getBoxIcon(
            box = box,
            editingBoxEmoji = editingBoxEmoji,
            editingEmojiPreview = editingEmojiPreview,
            boxIcons = boxIcons
        )

    private fun saveSnippetFirstSeenTimes() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val jsonStr = json.encodeToString(snippetFirstSeenTimes)
                userPreferencesRepository.updateSnippetFirstSeenJson(jsonStr)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }







}
