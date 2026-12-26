package com.android.snippets.viewmodel
import com.android.snippets.model.ShotScrollDirection
import com.android.snippets.model.ThemePreference

import android.app.Application
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.android.snippets.data.preferences.UserPreferencesRepository
import com.android.snippets.data.repository.CollectionRepository
import com.android.snippets.data.repository.PhotoRepository
import com.android.snippets.data.repository.RemoteShotsRepository
import com.android.snippets.model.Photo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject

@HiltViewModel
class ShotsViewModel @Inject constructor(
    application: Application,
    private val photoRepository: PhotoRepository,
    private val collectionRepository: CollectionRepository,
    private val remoteShotsRepository: RemoteShotsRepository,
    private val userPreferencesRepository: UserPreferencesRepository
) : AndroidViewModel(application) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    var photos by mutableStateOf<List<Photo>>(emptyList())
        private set

    var userBoxes by mutableStateOf<List<String>>(emptyList())
        private set

    var boxIcons by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    var boxNames by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    var boxOrder by mutableStateOf<List<String>>(emptyList())
        private set

    var otherUsersLiveShots by mutableStateOf<List<Photo>>(emptyList())
        private set

    var isRefreshing by mutableStateOf(false)
        private set

    private var remoteShotsJob: kotlinx.coroutines.Job? = null

    var shotLikeCounts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    var favoritedShotIds by mutableStateOf<Set<String>>(emptySet())
        private set

    val liveShots: List<Photo>
        get() = photos.filter { !it.name.isNullOrBlank() && it.snippets.isNotEmpty() }

    fun getTotalLiveShotsCount(): Int = liveShots.size

    var themePreference by mutableStateOf(userPreferencesRepository.cachedThemePreference ?: ThemePreference.SYSTEM)
        private set

    var useDynamicColors by mutableStateOf(true)
        private set

    var shotScrollDirection by mutableStateOf(ShotScrollDirection.VERTICAL)
        private set

    var profileName by mutableStateOf("")
        private set

    var profilePhotoUri by mutableStateOf("")
        private set

    var currentShotIndex by mutableStateOf(0)
    var activeShotsSnapshot by mutableStateOf<List<Photo>>(emptyList())
    var activePhotoId by mutableStateOf<String?>(null)

    val currentPhoto: Photo? by derivedStateOf {
        val id = activePhotoId
        if (id != null) {
            photos.find { it.id == id }
                ?: otherUsersLiveShots.find { it.id == id }
                ?: activeShotsSnapshot.firstOrNull { it.id == id }
        } else {
            activeShotsSnapshot.getOrNull(currentShotIndex)
                ?: activeShotsSnapshot.firstOrNull()
                ?: photos.firstOrNull()
        }
    }

    init {
        viewModelScope.launch {
            photoRepository.allPhotosFlow.collectLatest {
                photos = it
            }
        }
        viewModelScope.launch {
            collectionRepository.allCollectionsFlow.collectLatest { collections ->
                userBoxes = collections.map { it.name }
                val dbIcons = collections
                    .mapNotNull { col -> col.icon?.takeIf { it.isNotBlank() }?.let { col.name to it } }
                    .toMap()
                boxIcons = boxIcons + dbIcons
            }
        }
        startObservingRemoteShots()
        viewModelScope.launch {
            remoteShotsRepository.observeMyShotLikes().collectLatest {
                shotLikeCounts = it
            }
        }
        viewModelScope.launch {
            userPreferencesRepository.userPreferencesFlow.collectLatest { prefs ->
                themePreference = when (prefs.themePreference.uppercase()) {
                    "LIGHT" -> ThemePreference.LIGHT
                    "DARK" -> ThemePreference.DARK
                    else -> ThemePreference.SYSTEM
                }
                useDynamicColors = prefs.useDynamicColors
                shotScrollDirection = when (prefs.shotScrollDirection.uppercase()) {
                    "HORIZONTAL" -> ShotScrollDirection.HORIZONTAL
                    else -> ShotScrollDirection.VERTICAL
                }
                profileName = prefs.profileName
                profilePhotoUri = prefs.profilePhotoUri
                boxNames = runCatching {
                    json.decodeFromString<Map<String, String>>(prefs.boxNamesJson)
                }.getOrDefault(emptyMap())
                boxOrder = runCatching {
                    json.decodeFromString<List<String>>(prefs.boxOrderJson)
                }.getOrDefault(emptyList())
                val mergedIcons = boxIcons.toMutableMap()
                if (prefs.homeBoxIcon.isNotBlank()) mergedIcons["Home"] = prefs.homeBoxIcon
                if (prefs.box1Icon.isNotBlank()) mergedIcons["Box"] = prefs.box1Icon
                boxIcons = mergedIcons
            }
        }
    }

    fun openShot(shots: List<Photo>, index: Int) {
        if (shots.isEmpty()) return
        val target = shots.getOrNull(index) ?: shots.firstOrNull() ?: return
        activePhotoId = target.id
        activeShotsSnapshot = listOf(target)
        currentShotIndex = 0
    }

    fun openShot(index: Int) {
        val target = photos.getOrNull(index)
        if (target != null) {
            openShot(listOf(target), 0)
        }
    }

    fun openShotForPhoto(photoId: String) {
        activePhotoId = photoId
        val targetPhoto = photos.find { it.id == photoId }
            ?: otherUsersLiveShots.find { it.id == photoId }
        if (targetPhoto != null) {
            activeShotsSnapshot = listOf(targetPhoto)
            currentShotIndex = 0
        }
    }

    fun openPlaylistByIds(photoIds: List<String>, startIndex: Int = 0) {
        val resolved = photoIds.mapNotNull { id ->
            photos.find { it.id == id } ?: otherUsersLiveShots.find { it.id == id }
        }
        activePhotoId = null
        activeShotsSnapshot = resolved
        currentShotIndex = startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
    }

    private fun startObservingRemoteShots() {
        remoteShotsJob?.cancel()
        remoteShotsJob = viewModelScope.launch {
            remoteShotsRepository.observeOtherUsersLiveShots().collectLatest {
                otherUsersLiveShots = it
            }
        }
    }

    fun refreshShots() {
        if (isRefreshing) return
        viewModelScope.launch {
            isRefreshing = true
            startObservingRemoteShots()
            kotlinx.coroutines.delay(650L)
            isRefreshing = false
        }
    }

    fun checkShotLiked(shotId: String) {
        viewModelScope.launch {
            val liked = remoteShotsRepository.isShotLikedByMe(shotId)
            favoritedShotIds = if (liked) {
                favoritedShotIds + shotId
            } else {
                favoritedShotIds - shotId
            }
        }
    }

    fun toggleShotLike(shotId: String) {
        val wasLiked = shotId in favoritedShotIds
        favoritedShotIds = if (wasLiked) favoritedShotIds - shotId else favoritedShotIds + shotId
        viewModelScope.launch {
            val result = remoteShotsRepository.toggleLike(shotId)
            result.onSuccess { nowLiked ->
                favoritedShotIds = if (nowLiked) favoritedShotIds + shotId else favoritedShotIds - shotId
            }.onFailure {
                // Roll back optimistic state on failure
                favoritedShotIds = if (wasLiked) favoritedShotIds + shotId else favoritedShotIds - shotId
            }
        }
    }

    fun onShotViewed(photoId: String) {
        markAsViewed(photoId)
    }

    private fun markAsViewed(id: String) {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable).launch {
            val now = System.currentTimeMillis()
            val existing = photos.find { it.id == id } ?: photoRepository.getPhotoById(id) ?: return@launch
            val safeLastViewed = maxOf(now, existing.snippetsAddedTime)

            if (existing.isViewed && existing.lastViewedTime >= safeLastViewed) {
                return@launch
            }

            val updatedPhoto = existing.copy(isViewed = true, lastViewedTime = safeLastViewed)
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                photos = photos.map { if (it.id == id) updatedPhoto else it }
                if (activeShotsSnapshot.any { it.id == id }) {
                    activeShotsSnapshot = activeShotsSnapshot.map { if (it.id == id) updatedPhoto else it }
                }
            }

            photoRepository.updatePhoto(updatedPhoto)
        }
    }
}
