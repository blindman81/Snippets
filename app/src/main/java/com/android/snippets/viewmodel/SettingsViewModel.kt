package com.android.snippets.viewmodel
import com.android.snippets.model.ThemePreference

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.android.snippets.SnippetsApplication
import com.android.snippets.data.preferences.UserPreferencesRepository
import com.android.snippets.ui.theme.applyApplicationNightMode
import com.android.snippets.ui.util.CookieTiltController
import com.android.snippets.ui.util.HazeBlurController
import com.android.snippets.logic.AutoBackupWorker
import com.android.snippets.logic.ExportBackupWorker
import com.android.snippets.logic.RestoreBackupWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    application: Application,
    private val userPreferencesRepository: UserPreferencesRepository
) : AndroidViewModel(application) {

    var themePreference by mutableStateOf(userPreferencesRepository.cachedThemePreference ?: ThemePreference.SYSTEM)
        private set
    var useDynamicColors by mutableStateOf(true)
        private set
    var expandLabelIcon by mutableStateOf(false)
        private set
    var expandCalendarIcon by mutableStateOf(false)
        private set
    var expandLocationIcon by mutableStateOf(false)
        private set
    var showSnippetPhotoCount by mutableStateOf(false)
        private set
    var cookieOrientationTilt by mutableStateOf(userPreferencesRepository.cachedCookieOrientationTilt ?: true)
        private set
    var reduceBlurEffects by mutableStateOf(userPreferencesRepository.cachedReduceBlurEffects ?: false)
        private set
    var showAddSnippetButton by mutableStateOf(false)
        private set
    var autoBackupSchedule by mutableStateOf(AutoBackupWorker.SCHEDULE_DISABLED)
        private set

    private val persistenceScope
        get() = (getApplication<Application>() as? SnippetsApplication)?.applicationScope ?: viewModelScope

    init {
        viewModelScope.launch {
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
                    if (useDynamicColors != prefs.useDynamicColors) {
                        useDynamicColors = prefs.useDynamicColors
                    }
                    if (expandLabelIcon != prefs.expandLabelIcon) {
                        expandLabelIcon = prefs.expandLabelIcon
                    }
                    if (expandCalendarIcon != prefs.expandCalendarIcon) {
                        expandCalendarIcon = prefs.expandCalendarIcon
                    }
                    if (expandLocationIcon != prefs.expandLocationIcon) {
                        expandLocationIcon = prefs.expandLocationIcon
                    }
                    if (showSnippetPhotoCount != prefs.showSnippetPhotoCount) {
                        showSnippetPhotoCount = prefs.showSnippetPhotoCount
                    }
                    if (cookieOrientationTilt != prefs.cookieOrientationTilt) {
                        cookieOrientationTilt = prefs.cookieOrientationTilt
                    }
                    if (reduceBlurEffects != prefs.reduceBlurEffects) {
                        reduceBlurEffects = prefs.reduceBlurEffects
                    }
                    if (showAddSnippetButton != prefs.showAddSnippetButton) {
                        showAddSnippetButton = prefs.showAddSnippetButton
                    }
                    val normalizedSchedule = AutoBackupWorker.normalizeSchedule(prefs.autoBackupSchedule)
                    if (autoBackupSchedule != normalizedSchedule) {
                        autoBackupSchedule = normalizedSchedule
                    }
                }
        }
    }

    fun updateThemePreference(pref: ThemePreference) {
        if (themePreference == pref) return
        themePreference = pref
        userPreferencesRepository.cachedThemePreference = pref
        applyApplicationNightMode(getApplication(), pref)
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateThemePreference(pref.name)
        }
    }

    fun updateExpandLabelIcon(expand: Boolean) {
        if (expandLabelIcon == expand) return
        expandLabelIcon = expand
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateExpandLabelIcon(expand)
        }
    }

    fun updateExpandCalendarIcon(expand: Boolean) {
        if (expandCalendarIcon == expand) return
        expandCalendarIcon = expand
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateExpandCalendarIcon(expand)
        }
    }

    fun updateExpandLocationIcon(expand: Boolean) {
        if (expandLocationIcon == expand) return
        expandLocationIcon = expand
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateExpandLocationIcon(expand)
        }
    }

    fun updateShowSnippetPhotoCount(show: Boolean) {
        if (showSnippetPhotoCount == show) return
        showSnippetPhotoCount = show
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateShowSnippetPhotoCount(show)
        }
    }

    fun updateCookieOrientationTilt(enabled: Boolean) {
        if (cookieOrientationTilt == enabled) return
        cookieOrientationTilt = enabled
        userPreferencesRepository.cacheCookieOrientationTiltSync(enabled)
        CookieTiltController.isGloballyEnabled = enabled
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateCookieOrientationTilt(enabled)
        }
    }

    fun updateReduceBlurEffects(reduce: Boolean) {
        if (reduceBlurEffects == reduce) return
        reduceBlurEffects = reduce
        userPreferencesRepository.cacheReduceBlurEffectsSync(reduce)
        HazeBlurController.reduceBlurEffects = reduce
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateReduceBlurEffects(reduce)
        }
    }

    fun updateShowAddSnippetButton(show: Boolean) {
        if (showAddSnippetButton == show) return
        showAddSnippetButton = show
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateShowAddSnippetButton(show)
        }
    }

    fun updateAutoBackupSchedule(schedule: String) {
        val normalized = AutoBackupWorker.normalizeSchedule(schedule)
        if (autoBackupSchedule == normalized) return
        autoBackupSchedule = normalized
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateAutoBackupSchedule(normalized)
            AutoBackupWorker.schedule(getApplication(), normalized)
        }
    }

    fun exportBackupToFile(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        appContext.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )

        val request = OneTimeWorkRequestBuilder<ExportBackupWorker>()
            .setInputData(workDataOf(ExportBackupWorker.OUTPUT_URI to uri.toString()))
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            ExportBackupWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    fun restoreBackupFromFile(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        appContext.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )

        val request = OneTimeWorkRequestBuilder<RestoreBackupWorker>()
            .setInputData(workDataOf(RestoreBackupWorker.INPUT_URI to uri.toString()))
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            RestoreBackupWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    fun importBackupFromFile(context: Context, uri: Uri) = restoreBackupFromFile(context, uri)
}
