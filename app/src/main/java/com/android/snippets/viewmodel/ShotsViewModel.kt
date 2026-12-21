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
import com.android.snippets.data.repository.PhotoRepository
import com.android.snippets.model.Photo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class ShotsViewModel @Inject constructor(
    application: Application,
    private val photoRepository: PhotoRepository,
    private val userPreferencesRepository: UserPreferencesRepository
) : AndroidViewModel(application) {

    var photos by mutableStateOf<List<Photo>>(emptyList())
        private set

    var themePreference by mutableStateOf(userPreferencesRepository.cachedThemePreference ?: ThemePreference.SYSTEM)
        private set

    var useDynamicColors by mutableStateOf(true)
        private set

    var shotScrollDirection by mutableStateOf(ShotScrollDirection.VERTICAL)
        private set

    var currentShotIndex by mutableStateOf(0)
    var activeShotsSnapshot by mutableStateOf<List<Photo>>(emptyList())
    var activePhotoId by mutableStateOf<String?>(null)

    val currentPhoto: Photo? by derivedStateOf {
        val id = activePhotoId
        if (id != null) {
            photos.find { it.id == id } ?: activeShotsSnapshot.firstOrNull { it.id == id }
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
        if (targetPhoto != null) {
            activeShotsSnapshot = listOf(targetPhoto)
            currentShotIndex = 0
        }
    }

    fun openPlaylistByIds(photoIds: List<String>, startIndex: Int = 0) {
        val resolved = photoIds.mapNotNull { id -> photos.find { it.id == id } }
        activePhotoId = null
        activeShotsSnapshot = resolved
        currentShotIndex = startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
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
