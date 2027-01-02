package com.android.snippets.viewmodel
import com.android.snippets.model.FontPreference
import com.android.snippets.model.ShotScrollDirection
import com.android.snippets.model.ThemePreference

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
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
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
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
    var customFontName by mutableStateOf(userPreferencesRepository.getCachedCustomFontNameSync())
        private set
    var customFontPath by mutableStateOf(userPreferencesRepository.getCachedCustomFontPathSync())
        private set
    var hapticFeedbackEnabled by mutableStateOf(true)
        private set
    var expandLabelIcon by mutableStateOf(false)
        private set
    var expandCalendarIcon by mutableStateOf(false)
        private set
    var expandLocationIcon by mutableStateOf(false)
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
                        "GOOGLE_SANS_FLEX" -> FontPreference.GOOGLE_SANS_FLEX
                        "ROBOTO_FLEX" -> FontPreference.ROBOTO_FLEX
                        "CUSTOM" -> FontPreference.CUSTOM
                        else -> FontPreference.SYSTEM
                    }
                    if (fontPreference != resolvedFont) {
                        fontPreference = resolvedFont
                    }
                    if (customFontName != prefs.customFontName) {
                        customFontName = prefs.customFontName
                    }
                    if (customFontPath != prefs.customFontPath) {
                        customFontPath = prefs.customFontPath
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

    fun importCustomFontFromUri(
        context: Context,
        uri: Uri,
        onError: (String) -> Unit
    ) {
        val appContext = context.applicationContext
        persistenceScope.launch(Dispatchers.IO) {
            val resolver = appContext.contentResolver
            val rawName = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Custom Font"

            val ext = rawName.substringAfterLast('.', "").lowercase()
            if (ext !in setOf("ttf", "otf", "ttc")) {
                withContext(Dispatchers.Main) {
                    onError("Please select a .ttf, .otf, or .ttc font file")
                }
                return@launch
            }

            val fontsDir = File(appContext.filesDir, "fonts").apply {
                if (!exists()) mkdirs()
            }
            val destFile = File(fontsDir, "custom_font_${System.currentTimeMillis()}.$ext")
            val copied = runCatching {
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } != null
            }.getOrDefault(false)

            if (!copied || !destFile.exists() || destFile.length() == 0L) {
                destFile.delete()
                withContext(Dispatchers.Main) {
                    onError("Could not read font file")
                }
                return@launch
            }

            val isValidTypeface = runCatching {
                Typeface.createFromFile(destFile)
                true
            }.getOrDefault(false)

            if (!isValidTypeface) {
                destFile.delete()
                withContext(Dispatchers.Main) {
                    onError("Invalid font file")
                }
                return@launch
            }

            val previousPath = customFontPath
            if (previousPath.isNotBlank() && previousPath != destFile.absolutePath) {
                runCatching {
                    val prevFile = File(previousPath)
                    if (prevFile.exists() && prevFile.parentFile == fontsDir) {
                        prevFile.delete()
                    }
                }
            }

            val displayName = readFontDisplayName(destFile)
                ?.takeIf { it.isNotBlank() }
                ?: rawName.substringBeforeLast('.').ifBlank { "Custom Font" }
            userPreferencesRepository.updateCustomFont(displayName, destFile.absolutePath)
            withContext(Dispatchers.Main) {
                customFontName = displayName
                customFontPath = destFile.absolutePath
                fontPreference = FontPreference.CUSTOM
            }
        }
    }

    private fun readFontDisplayName(file: File): String? = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val sfntVersion = raf.readInt()
            val tableDirectoryOffset = if (sfntVersion == 0x74746366) { // "ttcf"
                raf.readUnsignedShort() // majorVersion
                raf.readUnsignedShort() // minorVersion
                val numFonts = raf.readInt()
                if (numFonts <= 0) return@use null
                val firstFontOffset = raf.readInt().toLong() and 0xFFFFFFFFL
                raf.seek(firstFontOffset + 4L)
                firstFontOffset
            } else {
                0L
            }

            val numTables = raf.readUnsignedShort()
            raf.seek(tableDirectoryOffset + 12L)

            var nameTableOffset = -1L
            repeat(numTables) {
                val tag = raf.readInt()
                raf.readInt() // checkSum
                val offset = raf.readInt().toLong() and 0xFFFFFFFFL
                raf.readInt() // length
                if (tag == 0x6E616D65) { // "name"
                    nameTableOffset = offset
                }
            }
            if (nameTableOffset < 0L) return@use null

            raf.seek(nameTableOffset + 2L) // skip format
            val count = raf.readUnsignedShort()
            val stringOffset = raf.readUnsignedShort().toLong()
            val storageStart = nameTableOffset + stringOffset

            var bestFullName: String? = null
            var bestFullNameScore = -1
            var bestFamilyName: String? = null
            var bestFamilyNameScore = -1

            repeat(count) {
                val recordOffset = nameTableOffset + 6L + it * 12L
                raf.seek(recordOffset)
                val platformId = raf.readUnsignedShort()
                val encodingId = raf.readUnsignedShort()
                val languageId = raf.readUnsignedShort()
                val nameId = raf.readUnsignedShort()
                val length = raf.readUnsignedShort()
                val strRelOffset = raf.readUnsignedShort().toLong()

                if ((nameId == 1 || nameId == 4) && length > 0 && length <= 512) {
                    val score = when {
                        platformId == 3 && languageId == 0x0409 && (encodingId == 1 || encodingId == 10) -> 4
                        platformId == 3 && (encodingId == 1 || encodingId == 10) -> 3
                        platformId == 0 -> 2
                        platformId == 1 && encodingId == 0 -> 1
                        else -> 0
                    }
                    if (score > 0) {
                        val bytes = ByteArray(length)
                        raf.seek(storageStart + strRelOffset)
                        raf.readFully(bytes)
                        val decoded = if (platformId == 3 || platformId == 0) {
                            String(bytes, StandardCharsets.UTF_16BE)
                        } else {
                            String(bytes, StandardCharsets.ISO_8859_1)
                        }.trim()
                        if (decoded.isNotBlank()) {
                            if (nameId == 4 && score > bestFullNameScore) {
                                bestFullName = decoded
                                bestFullNameScore = score
                            } else if (nameId == 1 && score > bestFamilyNameScore) {
                                bestFamilyName = decoded
                                bestFamilyNameScore = score
                            }
                        }
                    }
                }
            }

            bestFullName ?: bestFamilyName
        }
    }.getOrNull()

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
