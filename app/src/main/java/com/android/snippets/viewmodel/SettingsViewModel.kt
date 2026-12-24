package com.android.snippets.viewmodel
import com.android.snippets.model.FontPreference
import com.android.snippets.model.ShotScrollDirection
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
    var fontPreference by mutableStateOf(userPreferencesRepository.getCachedFontPreferenceSync())
        private set
    var hapticFeedbackEnabled by mutableStateOf(true)
        private set
    var expandLabelIcon by mutableStateOf(false)
        private set
    var expandCalendarIcon by mutableStateOf(false)
        private set
    var expandLocationIcon by mutableStateOf(false)
        private set
    var alwaysShowCardBadges by mutableStateOf(true)
        private set
    var showAddSnippetButton by mutableStateOf(false)
        private set
    var hideNavigationBarOnScroll by mutableStateOf(false)
        private set
    var shotScrollDirection by mutableStateOf(ShotScrollDirection.VERTICAL)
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
                    val resolvedFont = when (prefs.fontPreference.uppercase()) {
                        "ROBOTO_FLEX" -> FontPreference.ROBOTO_FLEX
                        "SYSTEM" -> FontPreference.SYSTEM
                        else -> FontPreference.GOOGLE_SANS_FLEX
                    }
                    if (fontPreference != resolvedFont) {
                        fontPreference = resolvedFont
                    }
                    if (hapticFeedbackEnabled != prefs.hapticFeedbackEnabled) {
                        hapticFeedbackEnabled = prefs.hapticFeedbackEnabled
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
                    if (alwaysShowCardBadges != prefs.alwaysShowCardBadges) {
                        alwaysShowCardBadges = prefs.alwaysShowCardBadges
                    }
                    if (showAddSnippetButton != prefs.showAddSnippetButton) {
                        showAddSnippetButton = prefs.showAddSnippetButton
                    }
                    if (hideNavigationBarOnScroll != prefs.hideNavigationBarOnScroll) {
                        hideNavigationBarOnScroll = prefs.hideNavigationBarOnScroll
                    }
                    val resolvedScrollDirection = when (prefs.shotScrollDirection.uppercase()) {
                        "HORIZONTAL" -> ShotScrollDirection.HORIZONTAL
                        else -> ShotScrollDirection.VERTICAL
                    }
                    if (shotScrollDirection != resolvedScrollDirection) {
                        shotScrollDirection = resolvedScrollDirection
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

    fun updateUseDynamicColors(enabled: Boolean) {
        if (useDynamicColors == enabled) return
        useDynamicColors = enabled
        userPreferencesRepository.cacheUseDynamicColorsSync(enabled)
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateUseDynamicColors(enabled)
        }
    }

    fun updateFontPreference(pref: FontPreference) {
        if (fontPreference == pref) return
        fontPreference = pref
        userPreferencesRepository.cacheFontPreferenceSync(pref)
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateFontPreference(pref)
        }
    }

    fun updateHapticFeedbackEnabled(enabled: Boolean) {
        if (hapticFeedbackEnabled == enabled) return
        hapticFeedbackEnabled = enabled
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateHapticFeedbackEnabled(enabled)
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

    fun updateAlwaysShowCardBadges(alwaysShow: Boolean) {
        if (alwaysShowCardBadges == alwaysShow) return
        alwaysShowCardBadges = alwaysShow
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateAlwaysShowCardBadges(alwaysShow)
        }
    }

    fun updateShowAddSnippetButton(show: Boolean) {
        if (showAddSnippetButton == show) return
        showAddSnippetButton = show
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateShowAddSnippetButton(show)
        }
    }

    fun updateHideNavigationBarOnScroll(hide: Boolean) {
        if (hideNavigationBarOnScroll == hide) return
        hideNavigationBarOnScroll = hide
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateHideNavigationBarOnScroll(hide)
        }
    }

    fun updateShotScrollDirection(direction: ShotScrollDirection) {
        if (shotScrollDirection == direction) return
        shotScrollDirection = direction
        persistenceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.updateShotScrollDirection(direction.name)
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
}
