package com.android.snippets.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.android.snippets.model.FontPreference
import com.android.snippets.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private const val USER_PREFERENCES_NAME = "snippets_prefs"

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = USER_PREFERENCES_NAME,
    produceMigrations = { context ->
        listOf(
            SharedPreferencesMigration(context, USER_PREFERENCES_NAME),
            SharedPreferencesMigration(context, "memory_notification_state")
        )
    }
)

/**
 * Data class representing the full set of user preferences for Snippets.
 */
data class UserPreferences(
    val themePreference: String = "SYSTEM",
    val useDynamicColors: Boolean = true,
    val fontPreference: String = FontPreference.SYSTEM.name,
    val customFontName: String = "",
    val customFontPath: String = "",
    val hapticFeedbackEnabled: Boolean = true,
    val expandLabelIcon: Boolean = false,
    val expandCalendarIcon: Boolean = false,
    val expandLocationIcon: Boolean = false,
    val shotScrollDirection: String = "VERTICAL",
    val autoBackupSchedule: String = "Disabled",
    val notificationReminderEnabled: Boolean = false,
    val notificationReminderHour: Int = 9,
    val notificationReminderMinute: Int = 0,
    val snippetSortType: String = "New",
    val isSortAscending: Boolean = true,
    val selectedFilterSnippets: Set<String> = emptySet(),
    val displayMode: String = "Day",
    val collectionDisplayModesJson: String = "{}",
    val photoSortType: String = "DateNewest",
    val collectionPhotoSortTypesJson: String = "{}",
    val snippetFirstSeenJson: String = "{}",
    val hasRequestedTileService: Boolean = false,
    val boxOrderJson: String = "[]",
    val boxNamesJson: String = "{}",
    val homeBoxIcon: String = "",
    val box1Icon: String = "",
    val profileName: String = "",
    val profilePhotoUri: String = ""
)

/**
 * Repository that manages user preferences using Jetpack Preferences DataStore.
 * Migrates existing data from SharedPreferences ("snippets_prefs") automatically.
 */
class UserPreferencesRepository(private val context: Context) {

    @Volatile
    var cachedThemePreference: ThemePreference? = null

    @Volatile
    var cachedFontPreference: FontPreference? = null

    @Volatile
    var cachedCustomFontName: String? = null

    @Volatile
    var cachedCustomFontPath: String? = null

    @Volatile
    var cachedUseDynamicColors: Boolean? = null

    @Volatile
    var cachedSnippetFirstSeenJson: String? = null

    private val themeSyncPrefs by lazy {
        context.applicationContext.getSharedPreferences(THEME_CACHE_PREFS, Context.MODE_PRIVATE)
    }

    /**
     * Reads the cached theme preference synchronously without blocking on DataStore I/O.
     * Falls back to legacy SharedPreferences on first run if no cache entry exists yet.
     */
    fun getCachedThemePreferenceSync(): ThemePreference {
        cachedThemePreference?.let { return it }
        val stored = themeSyncPrefs.getString(KEY_THEME_CACHE, null)
            ?: context.applicationContext
                .getSharedPreferences(USER_PREFERENCES_NAME, Context.MODE_PRIVATE)
                .getString("theme_preference", null)
        val parsed = parseThemePreference(stored)
        cachedThemePreference = parsed
        return parsed
    }

    fun cacheThemePreferenceSync(pref: ThemePreference) {
        cachedThemePreference = pref
        themeSyncPrefs.edit().putString(KEY_THEME_CACHE, pref.name).apply()
    }

    /**
     * Reads the cached font preference synchronously without blocking on DataStore I/O.
     * Falls back to legacy `use_system_font` preferences when no explicit font preference exists yet.
     */
    fun getCachedFontPreferenceSync(): FontPreference {
        cachedFontPreference?.let { return it }
        val stored = themeSyncPrefs.getString(KEY_FONT_CACHE, null)
            ?: context.applicationContext
                .getSharedPreferences(USER_PREFERENCES_NAME, Context.MODE_PRIVATE)
                .getString("font_preference", null)
        val parsed = if (stored != null) {
            parseFontPreference(stored)
        } else {
            val legacyUseSystemFont = if (themeSyncPrefs.contains(KEY_USE_SYSTEM_FONT_CACHE)) {
                themeSyncPrefs.getBoolean(KEY_USE_SYSTEM_FONT_CACHE, true)
            } else {
                context.applicationContext
                    .getSharedPreferences(USER_PREFERENCES_NAME, Context.MODE_PRIVATE)
                    .getBoolean("use_system_font", true)
            }
            if (legacyUseSystemFont) FontPreference.SYSTEM else FontPreference.GOOGLE_SANS_FLEX
        }
        cachedFontPreference = parsed
        return parsed
    }

    fun cacheFontPreferenceSync(fontPreference: FontPreference) {
        cachedFontPreference = fontPreference
        themeSyncPrefs.edit().putString(KEY_FONT_CACHE, fontPreference.name).apply()
    }

    fun getCachedCustomFontNameSync(): String {
        cachedCustomFontName?.let { return it }
        val stored = themeSyncPrefs.getString(KEY_CUSTOM_FONT_NAME_CACHE, null) ?: ""
        cachedCustomFontName = stored
        return stored
    }

    fun cacheCustomFontNameSync(name: String) {
        cachedCustomFontName = name
        themeSyncPrefs.edit().putString(KEY_CUSTOM_FONT_NAME_CACHE, name).apply()
    }

    fun getCachedCustomFontPathSync(): String {
        cachedCustomFontPath?.let { return it }
        val stored = themeSyncPrefs.getString(KEY_CUSTOM_FONT_PATH_CACHE, null) ?: ""
        cachedCustomFontPath = stored
        return stored
    }

    fun cacheCustomFontPathSync(path: String) {
        cachedCustomFontPath = path
        themeSyncPrefs.edit().putString(KEY_CUSTOM_FONT_PATH_CACHE, path).apply()
    }

    fun getCachedUseDynamicColorsSync(): Boolean {
        cachedUseDynamicColors?.let { return it }
        val stored = if (themeSyncPrefs.contains(KEY_USE_DYNAMIC_COLORS_CACHE)) {
            themeSyncPrefs.getBoolean(KEY_USE_DYNAMIC_COLORS_CACHE, true)
        } else {
            context.applicationContext
                .getSharedPreferences(USER_PREFERENCES_NAME, Context.MODE_PRIVATE)
                .getBoolean("use_dynamic_colors", true)
        }
        cachedUseDynamicColors = stored
        return stored
    }

    fun cacheUseDynamicColorsSync(useDynamicColors: Boolean) {
        cachedUseDynamicColors = useDynamicColors
        themeSyncPrefs.edit().putBoolean(KEY_USE_DYNAMIC_COLORS_CACHE, useDynamicColors).apply()
    }

    private fun parseThemePreference(raw: String?): ThemePreference {
        return when (raw?.uppercase()) {
            "LIGHT" -> ThemePreference.LIGHT
            "DARK" -> ThemePreference.DARK
            else -> ThemePreference.SYSTEM
        }
    }

    private fun parseFontPreference(raw: String?): FontPreference {
        return when (raw?.uppercase()) {
            "GOOGLE_SANS_FLEX" -> FontPreference.GOOGLE_SANS_FLEX
            "ROBOTO_FLEX" -> FontPreference.ROBOTO_FLEX
            "CUSTOM" -> FontPreference.CUSTOM
            else -> FontPreference.SYSTEM
        }
    }

    val dataStore: DataStore<Preferences> = context.dataStore

    object PreferencesKeys {
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val USE_DYNAMIC_COLORS = booleanPreferencesKey("use_dynamic_colors")
        val FONT_PREFERENCE = stringPreferencesKey("font_preference")
        val CUSTOM_FONT_NAME = stringPreferencesKey("custom_font_name")
        val CUSTOM_FONT_PATH = stringPreferencesKey("custom_font_path")
        val USE_SYSTEM_FONT = booleanPreferencesKey("use_system_font")
        val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val EXPAND_LABEL_ICON = booleanPreferencesKey("expand_label_icon")
        val EXPAND_PHOTO_NAME_ICON = booleanPreferencesKey("expand_photo_name_icon")
        val EXPAND_CALENDAR_ICON = booleanPreferencesKey("expand_calendar_icon")
        val EXPAND_DAY_AND_DATE_ICON = booleanPreferencesKey("expand_day_and_date_icon")
        val EXPAND_LOCATION_ICON = booleanPreferencesKey("expand_location_icon")
        val SHOT_SCROLL_DIRECTION = stringPreferencesKey("shot_scroll_direction")
        val AUTO_BACKUP_SCHEDULE = stringPreferencesKey("auto_backup_schedule")
        val NOTIFICATION_REMINDER_ENABLED = booleanPreferencesKey("notification_reminder_enabled")
        val NOTIFICATION_REMINDER_HOUR = intPreferencesKey("notification_reminder_hour")
        val NOTIFICATION_REMINDER_MINUTE = intPreferencesKey("notification_reminder_minute")
        val SNIPPET_SORT_TYPE = stringPreferencesKey("snippet_sort_type")
        val IS_SORT_ASCENDING = booleanPreferencesKey("is_sort_ascending")
        val SELECTED_FILTER_SNIPPETS = stringSetPreferencesKey("selected_filter_snippets")
        val DISPLAY_MODE = stringPreferencesKey("display_mode")
        val COLLECTION_DISPLAY_MODES_JSON = stringPreferencesKey("collection_display_modes_json")
        val PHOTO_SORT_TYPE = stringPreferencesKey("photo_sort_type")
        val COLLECTION_PHOTO_SORT_TYPES_JSON = stringPreferencesKey("collection_photo_sort_types_json")
        val SNIPPET_FIRST_SEEN_JSON = stringPreferencesKey("snippet_first_seen_json")
        val HAS_REQUESTED_TILE_SERVICE = booleanPreferencesKey("has_requested_tile_service")
        val BOX_ORDER_JSON = stringPreferencesKey("box_order_json")
        val BOX_NAMES_JSON = stringPreferencesKey("box_names_json")
        val HOME_BOX_ICON = stringPreferencesKey("home_box_icon")
        val BOX_1_ICON = stringPreferencesKey("box_1_icon")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val PROFILE_PHOTO_URI = stringPreferencesKey("profile_photo_uri")
    }

    /**
     * Flow emitting [UserPreferences] whenever stored preferences change.
     */
    val userPreferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            mapUserPreferences(preferences).also { cachedUseDynamicColors = it.useDynamicColors }
        }

    val themePreferenceFlow: Flow<String> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[PreferencesKeys.THEME_PREFERENCE] ?: "SYSTEM" }

    val fontPreferenceFlow: Flow<FontPreference> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            val raw = prefs[PreferencesKeys.FONT_PREFERENCE]
            val value = if (raw != null) {
                parseFontPreference(raw)
            } else if (prefs[PreferencesKeys.USE_SYSTEM_FONT] == false) {
                FontPreference.GOOGLE_SANS_FLEX
            } else {
                FontPreference.SYSTEM
            }
            cachedFontPreference = value
            value
        }

    val customFontPathFlow: Flow<String> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            val path = prefs[PreferencesKeys.CUSTOM_FONT_PATH] ?: ""
            cachedCustomFontPath = path
            path
        }

    val hapticFeedbackEnabledFlow: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] ?: true }

    val autoBackupScheduleFlow: Flow<String> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[PreferencesKeys.AUTO_BACKUP_SCHEDULE] ?: "Disabled" }

    private fun mapUserPreferences(preferences: Preferences): UserPreferences {
        val expandLabel = preferences[PreferencesKeys.EXPAND_LABEL_ICON]
            ?: preferences[PreferencesKeys.EXPAND_PHOTO_NAME_ICON] ?: false
        val expandCalendar = preferences[PreferencesKeys.EXPAND_CALENDAR_ICON]
            ?: preferences[PreferencesKeys.EXPAND_DAY_AND_DATE_ICON] ?: false
        val snippetFirstSeenJson = preferences[PreferencesKeys.SNIPPET_FIRST_SEEN_JSON] ?: "{}"
        cachedSnippetFirstSeenJson = snippetFirstSeenJson

        val rawFont = preferences[PreferencesKeys.FONT_PREFERENCE]
        val resolvedFont = if (rawFont != null) {
            parseFontPreference(rawFont).name
        } else if (preferences[PreferencesKeys.USE_SYSTEM_FONT] == false) {
            FontPreference.GOOGLE_SANS_FLEX.name
        } else {
            FontPreference.SYSTEM.name
        }

        return UserPreferences(
            themePreference = preferences[PreferencesKeys.THEME_PREFERENCE] ?: "SYSTEM",
            useDynamicColors = preferences[PreferencesKeys.USE_DYNAMIC_COLORS] ?: true,
            fontPreference = resolvedFont,
            customFontName = preferences[PreferencesKeys.CUSTOM_FONT_NAME] ?: "",
            customFontPath = preferences[PreferencesKeys.CUSTOM_FONT_PATH] ?: "",
            hapticFeedbackEnabled = preferences[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] ?: true,
            expandLabelIcon = expandLabel,
            expandCalendarIcon = expandCalendar,
            expandLocationIcon = preferences[PreferencesKeys.EXPAND_LOCATION_ICON] ?: false,
            shotScrollDirection = preferences[PreferencesKeys.SHOT_SCROLL_DIRECTION] ?: "VERTICAL",
            autoBackupSchedule = preferences[PreferencesKeys.AUTO_BACKUP_SCHEDULE] ?: "Disabled",
            notificationReminderEnabled = preferences[PreferencesKeys.NOTIFICATION_REMINDER_ENABLED] ?: false,
            notificationReminderHour = preferences[PreferencesKeys.NOTIFICATION_REMINDER_HOUR] ?: 9,
            notificationReminderMinute = preferences[PreferencesKeys.NOTIFICATION_REMINDER_MINUTE] ?: 0,
            snippetSortType = preferences[PreferencesKeys.SNIPPET_SORT_TYPE] ?: "New",
            isSortAscending = preferences[PreferencesKeys.IS_SORT_ASCENDING] ?: true,
            selectedFilterSnippets = preferences[PreferencesKeys.SELECTED_FILTER_SNIPPETS] ?: emptySet(),
            displayMode = preferences[PreferencesKeys.DISPLAY_MODE] ?: "Day",
            collectionDisplayModesJson = preferences[PreferencesKeys.COLLECTION_DISPLAY_MODES_JSON] ?: "{}",
            photoSortType = preferences[PreferencesKeys.PHOTO_SORT_TYPE] ?: "DateNewest",
            collectionPhotoSortTypesJson = preferences[PreferencesKeys.COLLECTION_PHOTO_SORT_TYPES_JSON] ?: "{}",
            snippetFirstSeenJson = snippetFirstSeenJson,
            hasRequestedTileService = preferences[PreferencesKeys.HAS_REQUESTED_TILE_SERVICE] ?: false,
            boxOrderJson = preferences[PreferencesKeys.BOX_ORDER_JSON] ?: "[]",
            boxNamesJson = preferences[PreferencesKeys.BOX_NAMES_JSON] ?: "{}",
            homeBoxIcon = preferences[PreferencesKeys.HOME_BOX_ICON] ?: "",
            box1Icon = preferences[PreferencesKeys.BOX_1_ICON] ?: "",
            profileName = preferences[PreferencesKeys.PROFILE_NAME] ?: "",
            profilePhotoUri = preferences[PreferencesKeys.PROFILE_PHOTO_URI] ?: ""
        )
    }

    suspend fun updateThemePreference(theme: String) {
        cacheThemePreferenceSync(parseThemePreference(theme))
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME_PREFERENCE] = theme
        }
    }

    suspend fun updateUseDynamicColors(useDynamicColors: Boolean) {
        cacheUseDynamicColorsSync(useDynamicColors)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_DYNAMIC_COLORS] = useDynamicColors
        }
    }

    suspend fun updateFontPreference(fontPreference: FontPreference) {
        cacheFontPreferenceSync(fontPreference)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FONT_PREFERENCE] = fontPreference.name
            preferences[PreferencesKeys.USE_SYSTEM_FONT] = fontPreference == FontPreference.SYSTEM
        }
    }

    suspend fun updateCustomFont(name: String, path: String) {
        cacheFontPreferenceSync(FontPreference.CUSTOM)
        cacheCustomFontNameSync(name)
        cacheCustomFontPathSync(path)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FONT_PREFERENCE] = FontPreference.CUSTOM.name
            preferences[PreferencesKeys.USE_SYSTEM_FONT] = false
            preferences[PreferencesKeys.CUSTOM_FONT_NAME] = name
            preferences[PreferencesKeys.CUSTOM_FONT_PATH] = path
        }
    }

    suspend fun updateHapticFeedbackEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] = enabled
        }
    }

    suspend fun updateExpandLabelIcon(expand: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPAND_LABEL_ICON] = expand
            preferences[PreferencesKeys.EXPAND_PHOTO_NAME_ICON] = expand
        }
    }

    suspend fun updateExpandCalendarIcon(expand: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPAND_CALENDAR_ICON] = expand
            preferences[PreferencesKeys.EXPAND_DAY_AND_DATE_ICON] = expand
        }
    }

    suspend fun updateExpandLocationIcon(expand: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPAND_LOCATION_ICON] = expand
        }
    }

    suspend fun updateShotScrollDirection(direction: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SHOT_SCROLL_DIRECTION] = direction
        }
    }

    suspend fun updateAutoBackupSchedule(schedule: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_BACKUP_SCHEDULE] = schedule
        }
    }

    suspend fun updateFilterState(
        snippetSortType: String,
        isSortAscending: Boolean,
        selectedFilterSnippets: Set<String>,
        displayMode: String,
        collectionDisplayModesJson: String,
        photoSortType: String,
        collectionPhotoSortTypesJson: String
    ) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SNIPPET_SORT_TYPE] = snippetSortType
            preferences[PreferencesKeys.IS_SORT_ASCENDING] = isSortAscending
            preferences[PreferencesKeys.SELECTED_FILTER_SNIPPETS] = selectedFilterSnippets
            preferences[PreferencesKeys.DISPLAY_MODE] = displayMode
            preferences[PreferencesKeys.COLLECTION_DISPLAY_MODES_JSON] = collectionDisplayModesJson
            preferences[PreferencesKeys.PHOTO_SORT_TYPE] = photoSortType
            preferences[PreferencesKeys.COLLECTION_PHOTO_SORT_TYPES_JSON] = collectionPhotoSortTypesJson
        }
    }

    suspend fun updateSnippetFirstSeenJson(json: String) {
        cachedSnippetFirstSeenJson = json
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SNIPPET_FIRST_SEEN_JSON] = json
        }
    }

    suspend fun restorePreferences(settings: Map<String, Any>) {
        (settings["theme_preference"] as? String)?.let {
            cacheThemePreferenceSync(parseThemePreference(it))
        }
        val restoredFont = (settings["font_preference"] as? String)?.let {
            parseFontPreference(it)
        } ?: (settings["use_system_font"] as? Boolean)?.let { useSystem ->
            if (useSystem) FontPreference.SYSTEM else FontPreference.GOOGLE_SANS_FLEX
        }
        restoredFont?.let { cacheFontPreferenceSync(it) }
        dataStore.edit { preferences ->
            (settings["theme_preference"] as? String)?.let { preferences[PreferencesKeys.THEME_PREFERENCE] = it }
            (settings["use_dynamic_colors"] as? Boolean)?.let { preferences[PreferencesKeys.USE_DYNAMIC_COLORS] = it }
            restoredFont?.let {
                preferences[PreferencesKeys.FONT_PREFERENCE] = it.name
                preferences[PreferencesKeys.USE_SYSTEM_FONT] = it == FontPreference.SYSTEM
            }
            (settings["haptic_feedback_enabled"] as? Boolean)?.let { preferences[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] = it }
            ((settings["expand_label_icon"] ?: settings["expand_photo_name_icon"]) as? Boolean)?.let {
                preferences[PreferencesKeys.EXPAND_LABEL_ICON] = it
                preferences[PreferencesKeys.EXPAND_PHOTO_NAME_ICON] = it
            }
            ((settings["expand_calendar_icon"] ?: settings["expand_day_and_date_icon"]) as? Boolean)?.let {
                preferences[PreferencesKeys.EXPAND_CALENDAR_ICON] = it
                preferences[PreferencesKeys.EXPAND_DAY_AND_DATE_ICON] = it
            }
            (settings["expand_location_icon"] as? Boolean)?.let { preferences[PreferencesKeys.EXPAND_LOCATION_ICON] = it }
            (settings["shot_scroll_direction"] as? String)?.let { preferences[PreferencesKeys.SHOT_SCROLL_DIRECTION] = it }
            (settings["auto_backup_schedule"] as? String)?.let { preferences[PreferencesKeys.AUTO_BACKUP_SCHEDULE] = it }
            (settings["profile_name"] as? String)?.let { preferences[PreferencesKeys.PROFILE_NAME] = it }
            (settings["profile_photo_uri"] as? String)?.let { preferences[PreferencesKeys.PROFILE_PHOTO_URI] = it }
            (settings["notification_reminder_enabled"] as? Boolean)?.let { preferences[PreferencesKeys.NOTIFICATION_REMINDER_ENABLED] = it }
            (settings["notification_reminder_hour"] as? Number)?.let { preferences[PreferencesKeys.NOTIFICATION_REMINDER_HOUR] = it.toInt() }
            (settings["notification_reminder_minute"] as? Number)?.let { preferences[PreferencesKeys.NOTIFICATION_REMINDER_MINUTE] = it.toInt() }
            (settings["snippet_sort_type"] as? String)?.let { preferences[PreferencesKeys.SNIPPET_SORT_TYPE] = it }
            (settings["is_sort_ascending"] as? Boolean)?.let { preferences[PreferencesKeys.IS_SORT_ASCENDING] = it }
            (settings["selected_filter_snippets"] as? Set<*>)
                ?.filterIsInstance<String>()
                ?.toSet()
                ?.let { preferences[PreferencesKeys.SELECTED_FILTER_SNIPPETS] = it }
            (settings["display_mode"] as? String)?.let { preferences[PreferencesKeys.DISPLAY_MODE] = it }
            (settings["collection_display_modes_json"] as? String)?.let { preferences[PreferencesKeys.COLLECTION_DISPLAY_MODES_JSON] = it }
            (settings["photo_sort_type"] as? String)?.let { preferences[PreferencesKeys.PHOTO_SORT_TYPE] = it }
            (settings["collection_photo_sort_types_json"] as? String)?.let { preferences[PreferencesKeys.COLLECTION_PHOTO_SORT_TYPES_JSON] = it }
            (settings["box_order_json"] as? String)?.let { preferences[PreferencesKeys.BOX_ORDER_JSON] = it }
            (settings["box_names_json"] as? String)?.let { preferences[PreferencesKeys.BOX_NAMES_JSON] = it }
            (settings["home_box_icon"] as? String)?.let { preferences[PreferencesKeys.HOME_BOX_ICON] = it }
            (settings["box_1_icon"] as? String)?.let { preferences[PreferencesKeys.BOX_1_ICON] = it }
        }
    }

    suspend fun updateBoxOrderJson(json: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.BOX_ORDER_JSON] = json
        }
    }

    suspend fun updateBoxNamesJson(json: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.BOX_NAMES_JSON] = json
        }
    }

    suspend fun updateHomeBoxIcon(icon: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HOME_BOX_ICON] = icon
        }
    }

    suspend fun updateBox1Icon(icon: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.BOX_1_ICON] = icon
        }
    }

    suspend fun updateHasRequestedTileService(requested: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_REQUESTED_TILE_SERVICE] = requested
        }
    }

    suspend fun updateProfileName(name: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PROFILE_NAME] = name
        }
    }

    suspend fun updateProfilePhotoUri(uri: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PROFILE_PHOTO_URI] = uri
        }
    }

    companion object {
        private const val THEME_CACHE_PREFS = "snippets_theme_cache"
        private const val KEY_THEME_CACHE = "cached_theme"
        private const val KEY_FONT_CACHE = "cached_font_preference"
        private const val KEY_CUSTOM_FONT_NAME_CACHE = "cached_custom_font_name"
        private const val KEY_CUSTOM_FONT_PATH_CACHE = "cached_custom_font_path"
        private const val KEY_USE_SYSTEM_FONT_CACHE = "cached_use_system_font"
        private const val KEY_USE_DYNAMIC_COLORS_CACHE = "cached_use_dynamic_colors"

        @Volatile
        private var INSTANCE: UserPreferencesRepository? = null

        fun getInstance(context: Context): UserPreferencesRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: UserPreferencesRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
