package com.android.snippets.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.android.snippets.SnippetsApplication
import com.android.snippets.data.preferences.UserPreferencesRepository
import com.android.snippets.logic.PhotoStorageManager
import com.android.snippets.model.ThemePreference
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    application: Application,
    private val userPreferencesRepository: UserPreferencesRepository
) : AndroidViewModel(application) {

    var themePreference by mutableStateOf(userPreferencesRepository.cachedThemePreference ?: ThemePreference.SYSTEM)
        private set

    val profileNameState = TextFieldState()

    var profilePhotoUri by mutableStateOf("")
        private set

    private val persistenceScope
        get() = (getApplication<Application>() as? SnippetsApplication)?.applicationScope ?: viewModelScope

    init {
        viewModelScope.launch {
            val initialPrefs = userPreferencesRepository.userPreferencesFlow.first()
            var lastPersistedName = initialPrefs.profileName
            if (profileNameState.text.isEmpty()) {
                profileNameState.setTextAndPlaceCursorAtEnd(initialPrefs.profileName)
            }
            profilePhotoUri = initialPrefs.profilePhotoUri

            launch {
                snapshotFlow { profileNameState.text.toString() }
                    .collect { name ->
                        if (name != lastPersistedName) {
                            lastPersistedName = name
                            persistenceScope.launch(Dispatchers.IO) {
                                userPreferencesRepository.updateProfileName(name)
                            }
                        }
                    }
            }

            userPreferencesRepository.userPreferencesFlow
                .flowOn(Dispatchers.Default)
                .collectLatest { prefs ->
                    val resolvedTheme = when (prefs.themePreference.uppercase()) {
                        "LIGHT" -> ThemePreference.LIGHT
                        "DARK" -> ThemePreference.DARK
                        else -> ThemePreference.SYSTEM
                    }
                    if (themePreference != resolvedTheme) {
                        themePreference = resolvedTheme
                    }
                    if (profilePhotoUri != prefs.profilePhotoUri) {
                        profilePhotoUri = prefs.profilePhotoUri
                    }
                }
        }
    }

    fun setProfilePhoto(uri: Uri) {
        val context = getApplication<Application>()
        val previousUri = profilePhotoUri
        persistenceScope.launch(Dispatchers.IO) {
            val savedUri = PhotoStorageManager.saveProfilePhotoToInternalStorage(context, uri)
            if (savedUri != null) {
                if (previousUri.isNotBlank()) {
                    PhotoStorageManager.deleteProfilePhotoFile(previousUri)
                }
                userPreferencesRepository.updateProfilePhotoUri(savedUri)
                withContext(Dispatchers.Main) {
                    profilePhotoUri = savedUri
                }
            }
        }
    }

    fun removeProfilePhoto() {
        val previousUri = profilePhotoUri
        profilePhotoUri = ""
        persistenceScope.launch(Dispatchers.IO) {
            if (previousUri.isNotBlank()) {
                PhotoStorageManager.deleteProfilePhotoFile(previousUri)
            }
            userPreferencesRepository.updateProfilePhotoUri("")
        }
    }
}
