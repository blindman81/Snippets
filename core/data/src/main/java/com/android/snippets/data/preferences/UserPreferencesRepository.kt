package com.android.snippets.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
    val useSystemFont: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val expandLabelIcon: Boolean = false,
    val expandCalendarIcon: Boolean = false,
    val expandLocationIcon: Boolean = false,
    val showAddSnippetButton: Boolean = false,
    val hideNavigationBarOnScroll: Boolean = false,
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
    val lastSeenYearlyRecapYear: Int = -1,
    val lastSeenMonthlyRecapPeriod: String = "",
    val lastNotifiedYearlyRecapYear: Int = -1,
    val lastNotifiedMonthlyRecapPeriod: String = "",
    val snippetFirstSeenJson: String = "{}",
    val hasPromptedNotificationPermission: Boolean = false,
    val hasRequestedTileService: Boolean = false,
    val boxOrderJson: String = "[]",
    val boxNamesJson: String = "{}",
    val homeBoxIcon: String = "",
    val box1Icon: String = ""
)

/**
 * Repository that manages user preferences using Jetpack Preferences DataStore.
 * Migrates existing data from SharedPreferences ("snippets_prefs") automatically.
 */
class UserPreferencesRepository(private val context: Context) {

    @Volatile
    var cachedThemePreference: ThemePreference? = null

    @Volatile
    var cachedUseSystemFont: Boolean? = null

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
     * Reads the cached system font preference synchronously without blocking on DataStore I/O.
     */
    fun getCachedUseSystemFontSync(): Boolean {
        cachedUseSystemFont?.let { return it }
        val stored = if (themeSyncPrefs.contains(KEY_USE_SYSTEM_FONT_CACHE)) {
            themeSyncPrefs.getBoolean(KEY_USE_SYSTEM_FONT_CACHE, false)
        } else {
            context.applicationContext
                .getSharedPreferences(USER_PREFERENCES_NAME, Context.MODE_PRIVATE)
                .getBoolean("use_system_font", false)
        }
        cachedUseSystemFont = stored
        return stored
    }

    fun cacheUseSystemFontSync(useSystemFont: Boolean) {
        cachedUseSystemFont = useSystemFont
        themeSyncPrefs.edit().putBoolean(KEY_USE_SYSTEM_FONT_CACHE, useSystemFont).apply()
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

    val dataStore: DataStore<Preferences> = context.dataStore

    object PreferencesKeys {
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val USE_DYNAMIC_COLORS = booleanPreferencesKey("use_dynamic_colors")
        val USE_SYSTEM_FONT = booleanPreferencesKey("use_system_font")
        val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val EXPAND_LABEL_ICON = booleanPreferencesKey("expand_label_icon")
        val EXPAND_PHOTO_NAME_ICON = booleanPreferencesKey("expand_photo_name_icon")
        val EXPAND_CALENDAR_ICON = booleanPreferencesKey("expand_calendar_icon")
        val EXPAND_DAY_AND_DATE_ICON = booleanPreferencesKey("expand_day_and_date_icon")
        val EXPAND_LOCATION_ICON = booleanPreferencesKey("expand_location_icon")
        val SHOW_ADD_SNIPPET_BUTTON = booleanPreferencesKey("show_add_snippet_button")
        val HIDE_NAVIGATION_BAR_ON_SCROLL = booleanPreferencesKey("hide_navigation_bar_on_scroll")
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
        val LAST_SEEN_YEARLY_RECAP_YEAR = intPreferencesKey("last_seen_yearly_recap_year")
        val LAST_SEEN_MONTHLY_RECAP_PERIOD = stringPreferencesKey("last_seen_monthly_recap_period")
        val LAST_NOTIFIED_YEARLY_RECAP_YEAR = intPreferencesKey("last_notified_yearly_recap_year")
        val LAST_NOTIFIED_MONTHLY_RECAP_PERIOD = stringPreferencesKey("last_notified_monthly_recap_period")
        val SNIPPET_FIRST_SEEN_JSON = stringPreferencesKey("snippet_first_seen_json")
        val MEMORY_POSTED_IDS = stringSetPreferencesKey("posted_ids")
        val LAST_NOTIFIED_MEMORY_CYCLE_START = longPreferencesKey("last_notified_memory_cycle_start")
        val HAS_PROMPTED_NOTIFICATION_PERMISSION = booleanPreferencesKey("has_prompted_notification_permission")
        val HAS_REQUESTED_TILE_SERVICE = booleanPreferencesKey("has_requested_tile_service")
        val BOX_ORDER_JSON = stringPreferencesKey("box_order_json")
        val BOX_NAMES_JSON = stringPreferencesKey("box_names_json")
        val HOME_BOX_ICON = stringPreferencesKey("home_box_icon")
        val BOX_1_ICON = stringPreferencesKey("box_1_icon")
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

    val useSystemFontFlow: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map {
            val value = it[PreferencesKeys.USE_SYSTEM_FONT] ?: false
            cachedUseSystemFont = value
            value
        }

    val hapticFeedbackEnabledFlow: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] ?: true }

    val autoBackupScheduleFlow: Flow<String> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[PreferencesKeys.AUTO_BACKUP_SCHEDULE] ?: "Disabled" }

    suspend fun getMemoryPostedIds(): Set<String> {
        return dataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .first()[PreferencesKeys.MEMORY_POSTED_IDS] ?: emptySet()
    }

    suspend fun addMemoryPostedId(photoId: String): Set<String> {
        var updated = emptySet<String>()
        dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.MEMORY_POSTED_IDS] ?: emptySet()
            updated = current + photoId
            preferences[PreferencesKeys.MEMORY_POSTED_IDS] = updated
        }
        return updated
    }

    suspend fun removeMemoryPostedId(photoId: String): Set<String> {
        var updated = emptySet<String>()
        dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.MEMORY_POSTED_IDS] ?: emptySet()
            updated = current - photoId
            preferences[PreferencesKeys.MEMORY_POSTED_IDS] = updated
        }
        return updated
    }

    suspend fun clearMemoryPostedIds() {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MEMORY_POSTED_IDS] = emptySet()
        }
    }

    suspend fun getLastNotifiedMemoryCycleStart(): Long {
        return dataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .first()[PreferencesKeys.LAST_NOTIFIED_MEMORY_CYCLE_START] ?: 0L
    }

    suspend fun setLastNotifiedMemoryCycleStart(cycleStart: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_NOTIFIED_MEMORY_CYCLE_START] = cycleStart
        }
    }

    private fun mapUserPreferences(preferences: Preferences): UserPreferences {
        val expandLabel = preferences[PreferencesKeys.EXPAND_LABEL_ICON]
            ?: preferences[PreferencesKeys.EXPAND_PHOTO_NAME_ICON] ?: false
        val expandCalendar = preferences[PreferencesKeys.EXPAND_CALENDAR_ICON]
            ?: preferences[PreferencesKeys.EXPAND_DAY_AND_DATE_ICON] ?: false
        val snippetFirstSeenJson = preferences[PreferencesKeys.SNIPPET_FIRST_SEEN_JSON] ?: "{}"
        cachedSnippetFirstSeenJson = snippetFirstSeenJson

        return UserPreferences(
            themePreference = preferences[PreferencesKeys.THEME_PREFERENCE] ?: "SYSTEM",
            useDynamicColors = preferences[PreferencesKeys.USE_DYNAMIC_COLORS] ?: true,
            useSystemFont = preferences[PreferencesKeys.USE_SYSTEM_FONT] ?: false,
            hapticFeedbackEnabled = preferences[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] ?: true,
            expandLabelIcon = expandLabel,
            expandCalendarIcon = expandCalendar,
            expandLocationIcon = preferences[PreferencesKeys.EXPAND_LOCATION_ICON] ?: false,
            showAddSnippetButton = preferences[PreferencesKeys.SHOW_ADD_SNIPPET_BUTTON] ?: false,
            hideNavigationBarOnScroll = preferences[PreferencesKeys.HIDE_NAVIGATION_BAR_ON_SCROLL] ?: false,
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
            lastSeenYearlyRecapYear = preferences[PreferencesKeys.LAST_SEEN_YEARLY_RECAP_YEAR] ?: -1,
            lastSeenMonthlyRecapPeriod = preferences[PreferencesKeys.LAST_SEEN_MONTHLY_RECAP_PERIOD] ?: "",
            lastNotifiedYearlyRecapYear = preferences[PreferencesKeys.LAST_NOTIFIED_YEARLY_RECAP_YEAR] ?: -1,
            lastNotifiedMonthlyRecapPeriod = preferences[PreferencesKeys.LAST_NOTIFIED_MONTHLY_RECAP_PERIOD] ?: "",
            snippetFirstSeenJson = snippetFirstSeenJson,
            hasPromptedNotificationPermission = preferences[PreferencesKeys.HAS_PROMPTED_NOTIFICATION_PERMISSION] ?: false,
            hasRequestedTileService = preferences[PreferencesKeys.HAS_REQUESTED_TILE_SERVICE] ?: false,
            boxOrderJson = preferences[PreferencesKeys.BOX_ORDER_JSON] ?: "[]",
            boxNamesJson = preferences[PreferencesKeys.BOX_NAMES_JSON] ?: "{}",
            homeBoxIcon = preferences[PreferencesKeys.HOME_BOX_ICON] ?: "",
            box1Icon = preferences[PreferencesKeys.BOX_1_ICON] ?: ""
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

    suspend fun updateUseSystemFont(useSystemFont: Boolean) {
        cacheUseSystemFontSync(useSystemFont)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_SYSTEM_FONT] = useSystemFont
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

    suspend fun updateShowAddSnippetButton(show: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SHOW_ADD_SNIPPET_BUTTON] = show
        }
    }

    suspend fun updateHideNavigationBarOnScroll(hide: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HIDE_NAVIGATION_BAR_ON_SCROLL] = hide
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

    suspend fun updateLastSeenYearlyRecapYear(year: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_SEEN_YEARLY_RECAP_YEAR] = year
        }
    }

    suspend fun updateLastSeenMonthlyRecapPeriod(period: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_SEEN_MONTHLY_RECAP_PERIOD] = period
        }
    }

    suspend fun updateLastNotifiedYearlyRecapYear(year: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_NOTIFIED_YEARLY_RECAP_YEAR] = year
        }
    }

    suspend fun updateLastNotifiedMonthlyRecapPeriod(period: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_NOTIFIED_MONTHLY_RECAP_PERIOD] = period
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
        (settings["use_system_font"] as? Boolean)?.let {
            cacheUseSystemFontSync(it)
        }
        dataStore.edit { preferences ->
            (settings["theme_preference"] as? String)?.let { preferences[PreferencesKeys.THEME_PREFERENCE] = it }
            (settings["use_dynamic_colors"] as? Boolean)?.let { preferences[PreferencesKeys.USE_DYNAMIC_COLORS] = it }
            (settings["use_system_font"] as? Boolean)?.let { preferences[PreferencesKeys.USE_SYSTEM_FONT] = it }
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
            (settings["show_add_snippet_button"] as? Boolean)?.let { preferences[PreferencesKeys.SHOW_ADD_SNIPPET_BUTTON] = it }
            (settings["hide_navigation_bar_on_scroll"] as? Boolean)?.let { preferences[PreferencesKeys.HIDE_NAVIGATION_BAR_ON_SCROLL] = it }
            (settings["auto_backup_schedule"] as? String)?.let { preferences[PreferencesKeys.AUTO_BACKUP_SCHEDULE] = it }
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
            (settings["last_seen_yearly_recap_year"] as? Number)?.let { preferences[PreferencesKeys.LAST_SEEN_YEARLY_RECAP_YEAR] = it.toInt() }
            (settings["last_seen_monthly_recap_period"] as? String)?.let { preferences[PreferencesKeys.LAST_SEEN_MONTHLY_RECAP_PERIOD] = it }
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

    suspend fun updateHasPromptedNotificationPermission(prompted: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_PROMPTED_NOTIFICATION_PERMISSION] = prompted
        }
    }

    suspend fun updateHasRequestedTileService(requested: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_REQUESTED_TILE_SERVICE] = requested
        }
    }

    companion object {
        private const val THEME_CACHE_PREFS = "snippets_theme_cache"
        private const val KEY_THEME_CACHE = "cached_theme"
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
