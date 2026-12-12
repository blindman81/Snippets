package com.android.snippets.viewmodel
import com.android.snippets.model.ThemePreference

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
import java.util.Calendar
import java.util.Locale
import java.text.SimpleDateFormat
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.android.snippets.logic.MemoryWorker
import com.android.snippets.logic.MemoryManager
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
    val userPreferencesRepository: UserPreferencesRepository
) : AndroidViewModel(application) {

    sealed interface RecapLaunchEvent {
        data class Monthly(val month: Int, val year: Int) : RecapLaunchEvent
        data class Yearly(val year: Int) : RecapLaunchEvent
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
        var cachedLocationNameMap: Map<String, String> = emptyMap()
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
            val locMap = if (cachedLocationNameMap.isNotEmpty()) {
                cachedLocationNameMap
            } else {
                com.android.snippets.ui.util.LocationUtils.buildLocationNameMap(cachedPhotos)
            }
            val uniqueLocs = if (cachedUniqueLocations.isNotEmpty()) {
                cachedUniqueLocations
            } else {
                com.android.snippets.ui.util.LocationUtils.buildUniqueLocations(cachedPhotos)
            }
            SnippetsUiState(
                photos = cachedPhotos,
                snippetFirstSeenTimes = cachedSnippetFirstSeenTimes,
                locationNameMap = locMap,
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
                val locMap = com.android.snippets.ui.util.LocationUtils.buildLocationNameMap(value)
                val uniqueLocs = com.android.snippets.ui.util.LocationUtils.buildUniqueLocations(value)
                val allSnippets = com.android.snippets.logic.SnippetManager.extractAllUniqueSnippets(
                    value,
                    sortType,
                    firstSeen
                )
                cachedLocationNameMap = locMap
                cachedUniqueLocations = uniqueLocs
                cachedAllUniqueSnippets = allSnippets
                _uiState.update {
                    if (it.photos === value) {
                        it.copy(
                            locationNameMap = locMap,
                            allUniqueLocations = uniqueLocs,
                            allUniqueSnippets = allSnippets
                        )
                    } else {
                        it
                    }
                }
            }
        } else {
            val locMap = com.android.snippets.ui.util.LocationUtils.buildLocationNameMap(value)
            val uniqueLocs = com.android.snippets.ui.util.LocationUtils.buildUniqueLocations(value)
            val allSnippets = com.android.snippets.logic.SnippetManager.extractAllUniqueSnippets(
                value,
                _uiState.value.snippetSortType,
                _uiState.value.snippetFirstSeenTimes
            )
            cachedLocationNameMap = locMap
            cachedUniqueLocations = uniqueLocs
            cachedAllUniqueSnippets = allSnippets
            _uiState.update {
                it.copy(
                    photos = value,
                    locationNameMap = locMap,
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

    var isCuratingMemories: Boolean
        get() = _uiState.value.isCuratingMemories
        set(value) { _uiState.update { it.copy(isCuratingMemories = value) } }

    var selectedFilterSnippets: List<String>
        get() = _uiState.value.selectedFilterSnippets
        set(value) { _uiState.update { it.copy(selectedFilterSnippets = value) } }

    var scrollToTopTrigger: Long
        get() = _uiState.value.scrollToTopTrigger
        private set(value) { _uiState.update { it.copy(scrollToTopTrigger = value) } }

    var pendingRecapLaunch: RecapLaunchEvent?
        get() = _uiState.value.pendingRecapLaunch
        set(value) { _uiState.update { it.copy(pendingRecapLaunch = value) } }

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

    var recapTitle: String
        get() = _uiState.value.recapTitle
        private set(value) { _uiState.update { it.copy(recapTitle = value) } }

    var recapPhotos: List<Photo>
        get() = _uiState.value.recapPhotos
        private set(value) { _uiState.update { it.copy(recapPhotos = value) } }

    var isYearlyRecap: Boolean
        get() = _uiState.value.isYearlyRecap
        private set(value) { _uiState.update { it.copy(isYearlyRecap = value) } }

    var recapMonth: Int
        get() = _uiState.value.recapMonth
        set(value) { _uiState.update { it.copy(recapMonth = value) } }

    var recapYear: Int
        get() = _uiState.value.recapYear
        set(value) { _uiState.update { it.copy(recapYear = value) } }

    var lastSeenYearlyRecapYear: Int
        get() = _uiState.value.lastSeenYearlyRecapYear
        private set(value) { _uiState.update { it.copy(lastSeenYearlyRecapYear = value) } }

    var lastSeenMonthlyRecapPeriod: String
        get() = _uiState.value.lastSeenMonthlyRecapPeriod
        private set(value) { _uiState.update { it.copy(lastSeenMonthlyRecapPeriod = value) } }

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

    @Volatile
    private var pendingBox1IconSaves = 0

    fun renameBox(box: String, newName: String?) {
        val normalizedBox = when (box) {
            "Home" -> "Box"
            "Favorites" -> "Box 1"
            else -> box
        }
        if (normalizedBox != "Box" && normalizedBox != "Box 1" && !userBoxes.contains(normalizedBox)) return

        val trimmed = newName?.trim()?.take(15)?.takeIf { it.isNotBlank() }
        val updatedNames = _uiState.value.boxNames.toMutableMap()
        if (normalizedBox == "Box") {
            updatedNames.remove("Home")
        } else if (normalizedBox == "Box 1") {
            updatedNames.remove("Favorites")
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
        editingEmojiPreview = if (box == "Box 1" || box == "Favorites") {
            ""
        } else if (box == "Box" || box == "Home") {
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
        } else if (finalName == "Box 1" || finalName == "Favorites") {
            saveBox1Icon(result.updatedIcons["Box 1"] ?: emoji.trim())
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

        if (finalName != "Box" && finalName != "Box 1" && finalName != "Favorites") {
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

    private fun saveBox1Icon(icon: String) {
        pendingBox1IconSaves++
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                userPreferencesRepository.updateBox1Icon(icon)
                BackupManager(getApplication()).dataChanged()
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    pendingBox1IconSaves = (pendingBox1IconSaves - 1).coerceAtLeast(0)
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

    var requestNotificationPermission: Boolean
        get() = _uiState.value.requestNotificationPermission
        set(value) { _uiState.update { it.copy(requestNotificationPermission = value) } }

    var hasPromptedNotificationPermission: Boolean
        get() = _uiState.value.hasPromptedNotificationPermission
        private set(value) { _uiState.update { it.copy(hasPromptedNotificationPermission = value) } }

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
            photos = com.android.snippets.logic.BoxManager.assignPhotosToBox(photos, selectedPhotoIds, box)
            savePhotos()
            
            val boxDisplayName = com.android.snippets.logic.BoxManager.getBoxDisplayName(box, userBoxes, boxNames)
            val message = "Added to $boxDisplayName"
            showSnackbar(
                message = message,
                actionLabel = "View",
                onAction = {
                    homeCurrentTab = box
                    navigateHome()
                }
            )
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

    var pendingFavoriteIntent: Boolean
        get() = _uiState.value.pendingFavoriteIntent
        set(value) { _uiState.update { it.copy(pendingFavoriteIntent = value) } }

    var pendingAddPhotoIntentToken: Long
        get() = _uiState.value.pendingAddPhotoIntentToken
        set(value) { _uiState.update { it.copy(pendingAddPhotoIntentToken = value) } }

    var pendingSearchIntentToken: Long
        get() = _uiState.value.pendingSearchIntentToken
        set(value) { _uiState.update { it.copy(pendingSearchIntentToken = value) } }

    private val storageMutex = Mutex()

    private data class UiPrefsSlice(
        val collectionPhotoSortTypesJson: String,
        val boxOrderJson: String,
        val boxNamesJson: String,
        val homeBoxIcon: String,
        val box1Icon: String,
        val snippetSortType: String,
        val hasPromptedNotificationPermission: Boolean,
        val hasRequestedTileService: Boolean,
        val lastSeenYearlyRecapYear: Int,
        val lastSeenMonthlyRecapPeriod: String,
        val isSortAscending: Boolean,
        val selectedFilterSnippets: Set<String>,
        val photoSortType: String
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
                        box1Icon = userPrefs.box1Icon,
                        snippetSortType = userPrefs.snippetSortType,
                        hasPromptedNotificationPermission = userPrefs.hasPromptedNotificationPermission,
                        hasRequestedTileService = userPrefs.hasRequestedTileService,
                        lastSeenYearlyRecapYear = userPrefs.lastSeenYearlyRecapYear,
                        lastSeenMonthlyRecapPeriod = userPrefs.lastSeenMonthlyRecapPeriod,
                        isSortAscending = userPrefs.isSortAscending,
                        selectedFilterSnippets = userPrefs.selectedFilterSnippets,
                        photoSortType = userPrefs.photoSortType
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
                        var updatedBoxIcons = if (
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
                        if (
                            pendingBox1IconSaves == 0 &&
                            current.editingBoxEmoji != "Box 1" &&
                            current.editingBoxEmoji != "Favorites"
                        ) {
                            val cleanBox1Icon = slice.box1Icon.trim().takeIf {
                                it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' }
                            }
                            updatedBoxIcons = if (cleanBox1Icon != null) {
                                updatedBoxIcons + ("Box 1" to cleanBox1Icon) + ("Favorites" to cleanBox1Icon)
                            } else {
                                updatedBoxIcons - "Box 1" - "Favorites"
                            }
                        }
                        current.copy(
                            hasPromptedNotificationPermission = slice.hasPromptedNotificationPermission,
                            hasRequestedTileService = slice.hasRequestedTileService,
                            lastSeenYearlyRecapYear = slice.lastSeenYearlyRecapYear,
                            lastSeenMonthlyRecapPeriod = slice.lastSeenMonthlyRecapPeriod,
                            snippetSortType = resolvedSnippetSort,
                            isSortAscending = slice.isSortAscending,
                            selectedFilterSnippets = if (current.filteringCategory != null) current.selectedFilterSnippets else slice.selectedFilterSnippets.toList(),
                            photoSortType = try { PhotoSortType.valueOf(slice.photoSortType) } catch (e: Exception) { PhotoSortType.DateNewest },
                            boxPhotoSortTypes = sortMap,
                            boxOrder = decodedBoxOrder,
                            boxNames = if (pendingBoxNameSaves == 0) decodedBoxNames else current.boxNames,
                            boxIcons = updatedBoxIcons,
                            allUniqueSnippets = allSnippets
                        )
                    }
                }
        }
        observeRepositoryFlows()
        if (cachedPhotos.isEmpty()) {
            loadAllData()
        }
    }

    private fun observeRepositoryFlows() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            collectionRepository.allCollectionsFlow.collect { entities ->
                val sorted = entities.sortedBy { it.orderIndex }
                val mappedNames = mutableListOf<String>()
                val mappedIcons = mutableMapOf<String, String>()
                var hasLegacyBox1 = false

                sorted.forEachIndexed { idx, entity ->
                    val expectedName = "Box ${idx + 2}"
                    val match = Regex("^Box (\\d+)$", RegexOption.IGNORE_CASE).find(entity.name)
                    val boxNum = match?.groupValues?.get(1)?.toIntOrNull()

                    if (entity.name == "Favorites") {
                        entity.icon?.takeIf { it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }?.let { mappedIcons["Favorites"] = it }
                    } else if (boxNum != null && boxNum >= 2) {
                        mappedNames.add(entity.name)
                        entity.icon?.takeIf { it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }?.let { mappedIcons[entity.name] = it }
                    } else {
                        hasLegacyBox1 = true
                        mappedNames.add(expectedName)
                        val icon = entity.icon?.takeIf { it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }
                            ?: if (entity.name.none { it in 'a'..'z' || it in 'A'..'Z' }) entity.name else ""
                        if (icon.isNotBlank()) {
                            mappedIcons[expectedName] = icon
                        }
                    }
                }

                if (hasLegacyBox1) {
                    try {
                        sorted.filter { it.name != "Favorites" }.forEach { collectionRepository.deleteCollection(it) }
                        mappedNames.forEachIndexed { idx, name ->
                            collectionRepository.insertCollection(
                                com.android.snippets.data.CollectionEntity(
                                    name = name,
                                    icon = mappedIcons[name] ?: "",
                                    orderIndex = idx
                                )
                            )
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (userBoxes != mappedNames) {
                        userBoxes = mappedNames
                    }
                    val preservedHomeIcon = boxIcons["Box"]?.takeIf { it.isNotBlank() }
                    val preservedBox1Icon = (boxIcons["Box 1"] ?: boxIcons["Favorites"])?.takeIf { it.isNotBlank() }
                    var mergedIcons: Map<String, String> = mappedIcons
                    if (preservedHomeIcon != null) {
                        mergedIcons = mergedIcons + ("Box" to preservedHomeIcon)
                    }
                    if (preservedBox1Icon != null) {
                        mergedIcons = mergedIcons + ("Box 1" to preservedBox1Icon) + ("Favorites" to preservedBox1Icon)
                    }
                    if (boxIcons != mergedIcons) {
                        boxIcons = mergedIcons
                    }
                }
            }
        }

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            photoRepository.allPhotosFlow.collect { roomPhotos ->
                val currentBoxes = _uiState.value.userBoxes
                val currentIcons = _uiState.value.boxIcons
                val targetFirstBox = currentBoxes.firstOrNull() ?: "Box 2"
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
                        if (!isFav) {
                            if (!cols.contains(targetFirstBox)) cols.add(targetFirstBox)
                        }
                        changed = true
                    }
                    val emojis = cols.filter { it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }
                    if (emojis.isNotEmpty()) {
                        emojis.forEach { em ->
                            cols.remove(em)
                            val b = iconToBoxMap[em] ?: targetFirstBox
                            if (!cols.contains(b)) cols.add(b)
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
                val locMap = com.android.snippets.ui.util.LocationUtils.buildLocationNameMap(processedPhotos)
                val uniqueLocs = com.android.snippets.ui.util.LocationUtils.buildUniqueLocations(processedPhotos)
                val allSnippets = com.android.snippets.logic.SnippetManager.extractAllUniqueSnippets(
                    processedPhotos,
                    _uiState.value.snippetSortType,
                    rebuiltFirstSeen
                )

                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    cachedPhotos = processedPhotos
                    cachedSnippetFirstSeenTimes = rebuiltFirstSeen
                    cachedLocationNameMap = locMap
                    cachedUniqueLocations = uniqueLocs
                    cachedAllUniqueSnippets = allSnippets
                    if (photos != processedPhotos) {
                        _uiState.update {
                            it.copy(
                                photos = processedPhotos,
                                snippetFirstSeenTimes = rebuiltFirstSeen,
                                locationNameMap = locMap,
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
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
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

            collectionEntities.sortedBy { it.orderIndex }.forEachIndexed { idx, entity ->
                val oldName = entity.name
                val match = Regex("^Box (\\d+)$", RegexOption.IGNORE_CASE).find(oldName)
                val boxNum = match?.groupValues?.get(1)?.toIntOrNull()
                val expectedName = "Box ${idx + 2}"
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

            val roomCollections = (if (needsMigration) migratedNames else collectionEntities.map { it.name })
                .filter { it != "Box" && it != "Home" && it != "Box 1" && it != "Favorites" }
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
            val currentBox1Icon = (_uiState.value.boxIcons["Box 1"] ?: _uiState.value.boxIcons["Favorites"])?.takeIf { it.isNotBlank() }
            if (currentBox1Icon != null) {
                loadedIcons["Box 1"] = currentBox1Icon
                loadedIcons["Favorites"] = currentBox1Icon
            }

            val targetFirstBox = roomCollections.firstOrNull() ?: "Box 2"
            val iconToBoxMap = loadedIcons.filter { (_, v) -> v.isNotBlank() && v.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }
                .entries.associate { (k, v) -> v to k }

            val changedMigratedPhotos = mutableListOf<Photo>()
            workingPhotos = workingPhotos.map { photo ->
                val cols = photo.collections.toMutableList()
                var pChanged = false
                var isFav = photo.isFavorite

                if (cols.contains("Favorites")) {
                    cols.remove("Favorites")
                    isFav = true
                    pChanged = true
                }
                if (cols.contains("Box 1")) {
                    cols.remove("Box 1")
                    if (!isFav) {
                        if (!cols.contains(targetFirstBox)) cols.add(targetFirstBox)
                    }
                    pChanged = true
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
                        if (!cols.contains(b)) cols.add(b)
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
                    collectionEntities.forEach { collectionRepository.deleteCollection(it) }
                    roomCollections.forEachIndexed { idx, name ->
                        collectionRepository.insertCollection(
                            com.android.snippets.data.CollectionEntity(
                                name = name,
                                icon = loadedIcons[name] ?: "",
                                orderIndex = idx
                            )
                        )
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
            val locMap = com.android.snippets.ui.util.LocationUtils.buildLocationNameMap(processedPhotos)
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
            cachedLocationNameMap = locMap
            cachedUniqueLocations = uniqueLocs
            cachedAllUniqueSnippets = allSnippets

            // 3. Surface UI immediately without artificial startup delay
            _uiState.update {
                it.copy(
                    photos = processedPhotos,
                    userBoxes = roomCollections,
                    boxIcons = loadedIcons,
                    snippetFirstSeenTimes = mergedFirstSeen,
                    locationNameMap = locMap,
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

            reconcileSurfacedMemories()
            reconcileMemoryNotifications()
            notifyIfCurrentCyclePending()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                checkAndTriggerRecapOnLaunch()
            }
        }
    }

    private suspend fun healAndResolvePhotosInBackground(app: Application, basePhotos: List<Photo>) {
        if (basePhotos.isEmpty()) return

        val (fileHealedPhotos, fileHealingNeeded) = com.android.snippets.logic.PhotoStorageManager.healFileUris(app, basePhotos)
        val (contentHealedPhotos, contentHealingNeeded) = com.android.snippets.logic.PhotoStorageManager.healContentUris(app, fileHealedPhotos)
        val (dimensionHealedPhotos, dimensionsHealingNeeded) = com.android.snippets.logic.PhotoStorageManager.backfillMissingDimensions(app, contentHealedPhotos)

        var healedList = dimensionHealedPhotos
        var dbNeedsUpdate = fileHealingNeeded || contentHealingNeeded || dimensionsHealingNeeded

        val needsLocationResolution = healedList.filter { !it.locationLink.isNullOrBlank() && it.locationName.isNullOrBlank() }
        if (needsLocationResolution.isNotEmpty()) {
            val locationDispatcher = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(4)
            val resolvedEntries = coroutineScope {
                needsLocationResolution.map { p ->
                    async(locationDispatcher) {
                        val link = p.locationLink ?: return@async null
                        val name = com.android.snippets.ui.util.LocationUtils.extractPlaceNameFromLink(link, app)
                            ?: try {
                                withTimeoutOrNull(1500L) {
                                    com.android.snippets.ui.util.LocationUtils.resolveUrlLocation(link, app)
                                }
                            } catch (_: Exception) {
                                null
                            }
                        if (!name.isNullOrBlank()) {
                            p.id to com.android.snippets.ui.util.LocationUtils.cleanLocationName(name)
                        } else null
                    }
                }.awaitAll().filterNotNull().toMap()
            }

            if (resolvedEntries.isNotEmpty()) {
                healedList = healedList.map { p ->
                    val resolvedName = resolvedEntries[p.id]
                    if (resolvedName != null && p.locationName.isNullOrBlank()) {
                        p.copy(locationName = resolvedName)
                    } else p
                }
                dbNeedsUpdate = true
            }
        }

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

    private fun reconcileSurfacedMemories(now: Long = System.currentTimeMillis()) {
        val result = MemoryManager.reconcileSurfacedMemories(photos, now)
        if (result != null) {
            photos = result.first
            lastSavePhotosJob = savePhotos()
            MemoryManager.scheduleNextCycleWork(getApplication())
            notifyIfCurrentCyclePending(now)
        }
    }

    fun onCycleBoundaryReached(cycleStartMs: Long = MemoryManager.getCurrentCycleStart()) {
        reconcileSurfacedMemories(cycleStartMs)
        notifyIfCurrentCyclePending(cycleStartMs)
    }

    fun notifyIfCurrentCyclePending(now: Long = System.currentTimeMillis()) {
        val currentPhotos = photos
        if (currentPhotos.isEmpty()) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            lastSavePhotosJob?.join()
            if (!MemoryWorker.canPostNotifications(getApplication()) || MemoryWorker.isInMemoryScreen) {
                return@launch
            }
            val currentCycleStart = MemoryManager.getCurrentCycleStart(now)
            val curated = MemoryManager.getCuratedMemories(currentPhotos, now)
                .take(MemoryManager.MEMORIES_PER_CYCLE)
            val unviewed = curated.filter { !it.isViewed }
            if (unviewed.isEmpty()) return@launch

            val lastNotifiedCycle = userPreferencesRepository.getLastNotifiedMemoryCycleStart()
            val postedIds = if (currentCycleStart != lastNotifiedCycle) {
                emptySet()
            } else {
                userPreferencesRepository.getMemoryPostedIds()
            }
            if (unviewed.any { it.id !in postedIds }) {
                MemoryManager.triggerImmediateCycleWork(getApplication())
            }
        }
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
        locationLink: String? = null,
        locationName: String? = null,
        collection: String? = null
    ) {
        if (uris.isEmpty()) return
        isAddingPhotos = true
        val targetLocation = locationLink?.trim()?.takeIf { it.isNotBlank() }
        val immediateName = locationName?.trim()?.takeIf { it.isNotBlank() }
            ?: targetLocation?.let { com.android.snippets.ui.util.LocationUtils.extractPlaceNameFromLink(it, getApplication()) }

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
                                if (collection != null && !duplicate.collections.contains(collection)) {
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
                                if (!targetLocation.isNullOrBlank() && updatedPhoto.locationLink.isNullOrBlank()) {
                                    updatedPhoto = updatedPhoto.copy(
                                        locationLink = targetLocation,
                                        locationName = immediateName ?: updatedPhoto.locationName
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
                                    locationLink = targetLocation,
                                    locationName = immediateName,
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

                    if (uris.size == 1 && !targetLocation.isNullOrBlank() && singleDetailToOpen != null) {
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

                if (uris.size == 1 && !targetLocation.isNullOrBlank() && immediateName == null &&
                    (targetLocation.startsWith("http://", ignoreCase = true) || targetLocation.startsWith("https://", ignoreCase = true))) {
                    val resolved = com.android.snippets.ui.util.LocationUtils.resolveUrlLocation(targetLocation, app)
                    if (!resolved.isNullOrBlank()) {
                        val clean = com.android.snippets.ui.util.LocationUtils.cleanLocationName(resolved)
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            photos = photos.map {
                                if (it.id == singleDetailToOpen && it.locationName.isNullOrBlank()) {
                                    it.copy(locationName = clean)
                                } else it
                            }
                            savePhotos()
                        }
                    }
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    isAddingPhotos = false
                }
            }
        }
    }

    fun addPhotosToHome(uris: List<Uri>, locationLink: String? = null, locationName: String? = null) {
        addPhotos(uris = uris, locationLink = locationLink, locationName = locationName)
    }

    fun addPhotosToBox(uris: List<Uri>, box: String, locationLink: String? = null, locationName: String? = null) {
        addPhotos(uris = uris, collection = box, locationLink = locationLink, locationName = locationName)
    }

    fun deleteBox(box: String) {
        if (box == "Box" || box == "Home" || box == "Box 1" || box == "Favorites" || !userBoxes.contains(box)) return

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

    private fun reconcileMemoryNotifications() {
        MemoryManager.reconcileMemoryNotifications(getApplication(), photos)
    }

    private fun cancelMemoryNotification(photoId: String) {
        MemoryManager.cancelMemoryNotification(getApplication(), photoId)
    }

    fun onNotificationPermissionGranted() {
        reconcileSurfacedMemories()
        reconcileMemoryNotifications()
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val curated = MemoryManager.getCuratedMemories(photos, now).take(MemoryManager.MEMORIES_PER_CYCLE)
            val unviewed = curated.filter { !it.isViewed }
            if (unviewed.isNotEmpty() && MemoryWorker.canPostNotifications(getApplication())) {
                MemoryManager.triggerImmediateCycleWork(getApplication())
            }
        }
    }

    fun markNotificationPermissionPrompted() {
        hasPromptedNotificationPermission = true
        viewModelScope.launch {
            userPreferencesRepository.updateHasPromptedNotificationPermission(true)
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

    fun testNotification() {
        requestNotificationPermission = true
        MemoryManager.testNotification(getApplication(), photos)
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
        reconcileSurfacedMemories()

        if (result.isFirstTimeAdded && result.wasAppEmptyBefore) {
            showSnackbar("You just created your first snippet! A new memory will be created soon.")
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

        if (result.emptiedMemory) {
            cancelMemoryNotification(photoId)
        }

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
        result.emptiedMemoryIds.forEach { cancelMemoryNotification(it) }

        snippetFirstSeenTimes = result.updatedFirstSeen
        saveSnippetFirstSeenTimes()

        if (selectedFilterSnippets.any { it.equals(snippet, ignoreCase = true) }) {
            selectedFilterSnippets = selectedFilterSnippets.filter { !it.equals(snippet, ignoreCase = true) }
            scrollToTop()
            saveFilterState()
        }
    }

    fun toggleFavorite(photoId: String) {
        updateSinglePhoto(photoId) { it.copy(isFavorite = !it.isFavorite) }
    }

    fun setPhotoRating(photoId: String, rating: Int) {
        updateSinglePhoto(photoId) { it.copy(rating = rating) }
    }

    fun updateLocationLink(photoId: String, link: String?, name: String? = null) {
        val trimmedLink = link?.trim()?.takeIf { it.isNotBlank() }
        val immediateName = name?.trim()?.takeIf { it.isNotBlank() }
            ?: trimmedLink?.let { com.android.snippets.ui.util.LocationUtils.extractPlaceNameFromLink(it, getApplication()) }

        photos = photos.map {
            if (it.id == photoId) it.copy(locationLink = trimmedLink, locationName = immediateName) else it
        }
        savePhotos()

        if (trimmedLink != null && immediateName == null && (trimmedLink.startsWith("http://", ignoreCase = true) || trimmedLink.startsWith("https://", ignoreCase = true))) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val resolved = com.android.snippets.ui.util.LocationUtils.resolveUrlLocation(trimmedLink, getApplication())
                if (!resolved.isNullOrBlank()) {
                    val clean = com.android.snippets.ui.util.LocationUtils.cleanLocationName(resolved)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        photos = photos.map {
                            if (it.id == photoId && it.locationName.isNullOrBlank()) {
                                it.copy(locationName = clean)
                            } else it
                        }
                        savePhotos()
                    }
                }
            }
        }
    }

    fun updatePhotoName(photoId: String, name: String?) {
        val trimmed = name?.trim()?.takeIf { it.isNotBlank() }?.take(25)
        updateSinglePhoto(photoId) { it.copy(name = trimmed) }
    }

    fun updatePhotoDetails(
        photoId: String,
        name: String?,
        link: String?,
        locationName: String?,
        rating: Int
    ) {
        val trimmedName = name?.trim()?.takeIf { it.isNotBlank() }?.take(25)
        val trimmedLink = link?.trim()?.takeIf { it.isNotBlank() }
        val immediateLocationName = locationName?.trim()?.takeIf { it.isNotBlank() }
            ?: trimmedLink?.let { com.android.snippets.ui.util.LocationUtils.extractPlaceNameFromLink(it, getApplication()) }
        val coercedRating = rating.coerceIn(0, 5)

        updateSinglePhoto(photoId) {
            it.copy(
                name = trimmedName,
                locationLink = trimmedLink,
                locationName = immediateLocationName,
                rating = coercedRating
            )
        }
        setPhotosInternal(photos, recomputeDerived = true)

        if (
            trimmedLink != null &&
            immediateLocationName == null &&
            (trimmedLink.startsWith("http://", ignoreCase = true) || trimmedLink.startsWith("https://", ignoreCase = true))
        ) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val resolved = com.android.snippets.ui.util.LocationUtils.resolveUrlLocation(trimmedLink, getApplication())
                if (!resolved.isNullOrBlank()) {
                    val clean = com.android.snippets.ui.util.LocationUtils.cleanLocationName(resolved)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        updateSinglePhoto(photoId) {
                            if (it.locationName.isNullOrBlank()) it.copy(locationName = clean) else it
                        }
                        setPhotosInternal(photos, recomputeDerived = true)
                    }
                }
            }
        }
    }
    fun deletePhoto(photoId: String, unpublish: Boolean = true) {
        val deletedPhoto = photos.find { it.id == photoId }
        deletedPhoto?.let { com.android.snippets.logic.PhotoStorageManager.deletePhotoFile(it.uriString) }
        photos = photos.filter { it.id != photoId }
        savePhotos()
        cancelMemoryNotification(photoId)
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
        selectedPhotoIds.forEach { cancelMemoryNotification(it) }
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
        reconcileSurfacedMemories()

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
        result.emptiedMemoryIds.forEach { cancelMemoryNotification(it) }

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
        result.emptiedMemoryIds.forEach { cancelMemoryNotification(it) }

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



    fun downloadPhotoCard(context: Context, photo: Photo, isDark: Boolean, bgColor: Int) {
        viewModelScope.launch {
            val pureSnippets = getPureSnippets(photo)
            PhotoCardExporter.downloadPhotoCard(context, photo, pureSnippets, isDark, bgColor)
        }
    }

    fun sharePhotoCard(context: Context, photo: Photo, isDark: Boolean, bgColor: Int) {
        viewModelScope.launch {
            val pureSnippets = getPureSnippets(photo)
            PhotoCardExporter.sharePhotoCard(context, photo, pureSnippets, isDark, bgColor)
        }
    }

    fun shareSelectedPhotos(context: Context) {
        if (selectedPhotoIds.isEmpty()) return
        
        viewModelScope.launch {
            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            val isDarkTheme = when (prefs.themePreference.uppercase()) {
                "LIGHT" -> false
                "DARK" -> true
                else -> (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
            val photosToShare = selectedPhotoIds.mapNotNull { photoId ->
                photos.find { it.id == photoId }?.let { it to getPureSnippets(it) }
            }
            if (PhotoCardExporter.shareMultipleCards(context, photosToShare, isDarkTheme)) {
                clearSelection()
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

    fun getPhotosForPeriod(month: Int?, year: Int): List<Photo> =
        com.android.snippets.logic.RecapManager.getRecapPhotos(photos, month, year)

    fun triggerMonthlyRecap(month: Int? = null, year: Int? = null) {
        val prevMonthCal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
        val targetMonth = month ?: prevMonthCal.get(Calendar.MONTH)
        val targetYear = year ?: if (month != null) Calendar.getInstance().get(Calendar.YEAR) else prevMonthCal.get(Calendar.YEAR)

        val monthCal = Calendar.getInstance().apply {
            set(Calendar.MONTH, targetMonth)
            set(Calendar.YEAR, targetYear)
        }
        val monthName = SimpleDateFormat("MMMM", Locale.getDefault()).format(monthCal.time)

        isYearlyRecap = false
        recapTitle = "$monthName Recap"
        recapPhotos = getPhotosForPeriod(month = targetMonth, year = targetYear)
        recapMonth = targetMonth
        recapYear = targetYear
    }

    fun triggerYearlyRecap(year: Int? = null) {
        val cal = Calendar.getInstance()
        val targetYear = year ?: (cal.get(Calendar.YEAR) - 1).coerceAtLeast(2020)

        isYearlyRecap = true
        recapTitle = "$targetYear Recap"
        recapPhotos = getPhotosForPeriod(month = null, year = targetYear)
        recapYear = targetYear
    }

    fun checkAndTriggerRecapOnLaunch() {
        if (photos.isEmpty()) return

        val now = Calendar.getInstance()
        val currentYear = now.get(Calendar.YEAR)
        val currentMonth = now.get(Calendar.MONTH)

        // 1. Check Yearly Recap: when entering a new year (e.g. in January) for previous completed year
        val prevYear = currentYear - 1
        if (currentMonth == Calendar.JANUARY && prevYear >= 2020) {
            if (lastSeenYearlyRecapYear != prevYear) {
                val yearlyPhotos = getPhotosForPeriod(month = null, year = prevYear)
                if (yearlyPhotos.isNotEmpty()) {
                    lastSeenYearlyRecapYear = prevYear
                    viewModelScope.launch {
                        userPreferencesRepository.updateLastSeenYearlyRecapYear(prevYear)
                        userPreferencesRepository.updateLastNotifiedYearlyRecapYear(prevYear)
                    }
                    triggerYearlyRecap(prevYear)
                    pendingRecapLaunch = RecapLaunchEvent.Yearly(prevYear)
                    return
                } else {
                    lastSeenYearlyRecapYear = prevYear
                    viewModelScope.launch {
                        userPreferencesRepository.updateLastSeenYearlyRecapYear(prevYear)
                        userPreferencesRepository.updateLastNotifiedYearlyRecapYear(prevYear)
                    }
                }
            }
        }

        // 2. Check Monthly Recap: for completed previous month
        val prevCal = (now.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
        val targetMonth = prevCal.get(Calendar.MONTH)
        val targetYear = prevCal.get(Calendar.YEAR)
        val recapKey = "${targetYear}_${targetMonth}"

        if (lastSeenMonthlyRecapPeriod != recapKey) {
            val monthlyPhotos = getPhotosForPeriod(month = targetMonth, year = targetYear)
            if (monthlyPhotos.isNotEmpty()) {
                lastSeenMonthlyRecapPeriod = recapKey
                viewModelScope.launch {
                    userPreferencesRepository.updateLastSeenMonthlyRecapPeriod(recapKey)
                    userPreferencesRepository.updateLastNotifiedMonthlyRecapPeriod(recapKey)
                }
                triggerMonthlyRecap(targetMonth, targetYear)
                pendingRecapLaunch = RecapLaunchEvent.Monthly(targetMonth, targetYear)
            } else {
                // If there were no photos at all for that month, mark as seen to prevent repetitive checks
                lastSeenMonthlyRecapPeriod = recapKey
                viewModelScope.launch {
                    userPreferencesRepository.updateLastSeenMonthlyRecapPeriod(recapKey)
                    userPreferencesRepository.updateLastNotifiedMonthlyRecapPeriod(recapKey)
                }
            }
        }
    }

    fun testRecapNotification(isYearly: Boolean = false) {
        requestNotificationPermission = true
        viewModelScope.launch {
            com.android.snippets.logic.RecapManager.testRecapNotification(getApplication(), photos, isYearly)
        }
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

    val locationNameMap: Map<String, String>
        get() = _uiState.value.locationNameMap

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
