package com.android.snippets.viewmodel

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.android.snippets.data.preferences.UserPreferencesRepository
import com.android.snippets.data.repository.PhotoRepository
import com.android.snippets.data.repository.RemoteShotsRepository
import com.android.snippets.logic.SnippetManager
import com.android.snippets.model.Photo
import com.android.snippets.model.ThemePreference
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.Calendar
import javax.inject.Inject

/**
 * Immutable UI state holding precomputed and cached statistics for [com.android.snippets.ui.StatsScreen].
 */
data class StatsUiState(
    val totalPhotos: Int = 0,
    val uniqueSnippetsCount: Int = 0,
    val mostUsedSnippet: String? = null,
    val mostUsedSnippetCount: Int = 0,
    val currentStreakDays: Int = 0,
    val photosThisMonthCount: Int = 0,
    val newSnippetsThisMonthCount: Int = 0,
    val mostUsedSnippetThisMonth: String? = null,
    val mostUsedSnippetThisMonthCount: Int = 0,
    val longestStreakDays: Int = 0,
    val halfStarCount: Int = 0,
    val fullStarCount: Int = 0,
    val topLocations: List<Pair<String, Int>> = emptyList(),
    val liveShotLikesCount: Int = 0,
    val profileName: String = "",
    val profilePhotoUri: String = ""
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    application: Application,
    private val photoRepository: PhotoRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val remoteShotsRepository: RemoteShotsRepository
) : AndroidViewModel(application) {

    private val json = Json { ignoreUnknownKeys = true }

    var themePreference by mutableStateOf(userPreferencesRepository.cachedThemePreference ?: ThemePreference.SYSTEM)
        private set

    var useDynamicColors by mutableStateOf(true)
        private set

    var profileName by mutableStateOf("")
        private set

    var profilePhotoUri by mutableStateOf("")
        private set

    private val _uiState = MutableStateFlow(buildInitialUiState())
    val uiState: StateFlow<StatsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            userPreferencesRepository.userPreferencesFlow.collectLatest { prefs ->
                themePreference = when (prefs.themePreference.uppercase()) {
                    "LIGHT" -> ThemePreference.LIGHT
                    "DARK" -> ThemePreference.DARK
                    else -> ThemePreference.SYSTEM
                }
                useDynamicColors = prefs.useDynamicColors
                profileName = prefs.profileName
                profilePhotoUri = prefs.profilePhotoUri
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            remoteShotsRepository.observeMyShotLikes().collectLatest { likesMap ->
                val totalLikes = likesMap.values.sum()
                val updated = _uiState.value.copy(liveShotLikesCount = totalLikes)
                cachedUiState = (cachedUiState ?: updated).copy(liveShotLikesCount = totalLikes)
                _uiState.value = updated
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            combine(
                photoRepository.allPhotosFlow,
                userPreferencesRepository.userPreferencesFlow
                    .map { it.snippetFirstSeenJson }
                    .distinctUntilChanged()
            ) { roomPhotos, firstSeenJson ->
                roomPhotos to firstSeenJson
            }.collectLatest { (roomPhotos, firstSeenJson) ->
                val photoKeys = roomPhotos.map { it.toStatsKey() }
                val combinedFirstSeen = mergeFirstSeenTimes(roomPhotos, firstSeenJson)
                val todayKey = currentDayKey()

                val existingCached = cachedUiState
                if (existingCached != null &&
                    cachedWithFullExif &&
                    cachedDayKey == todayKey &&
                    cachedPhotoKeys == photoKeys &&
                    cachedFirstSeenMap == combinedFirstSeen
                ) {
                    if (_uiState.value != existingCached) {
                        _uiState.value = existingCached
                    }
                    return@collectLatest
                }

                val computed = computeStats(
                    photos = roomPhotos,
                    firstSeenMap = combinedFirstSeen
                ).copy(liveShotLikesCount = cachedUiState?.liveShotLikesCount ?: _uiState.value.liveShotLikesCount)
                cachedUiState = computed
                cachedPhotoKeys = photoKeys
                cachedFirstSeenMap = combinedFirstSeen
                cachedDayKey = todayKey
                cachedWithFullExif = true
                _uiState.value = computed
            }
        }
    }

    private fun buildInitialUiState(): StatsUiState {
        val initialPhotos = SnippetsViewModel.cachedPhotos
        val initialKeys = initialPhotos.map { it.toStatsKey() }
        val initialFirstSeen = resolveInitialFirstSeenTimes(initialPhotos)
        val todayKey = currentDayKey()

        val cached = cachedUiState
        if (cached != null &&
            cachedDayKey == todayKey &&
            cachedPhotoKeys == initialKeys &&
            cachedFirstSeenMap == initialFirstSeen
        ) {
            return cached
        }

        if (initialPhotos.isEmpty()) {
            return cached ?: StatsUiState()
        }

        val immediate = computeStats(
            photos = initialPhotos,
            firstSeenMap = initialFirstSeen
        )
        cachedUiState = immediate
        cachedPhotoKeys = initialKeys
        cachedFirstSeenMap = initialFirstSeen
        cachedDayKey = todayKey
        cachedWithFullExif = false
        return immediate
    }

    private fun resolveInitialFirstSeenTimes(photos: List<Photo>): Map<String, Long> {
        val cachedJson = userPreferencesRepository.cachedSnippetFirstSeenJson
        if (cachedJson != null) {
            return mergeFirstSeenTimes(photos, cachedJson)
        }
        return SnippetsViewModel.cachedSnippetFirstSeenTimes.ifEmpty {
            SnippetManager.rebuildSnippetFirstSeenTimes(photos)
        }
    }

    private fun mergeFirstSeenTimes(photos: List<Photo>, firstSeenJson: String): Map<String, Long> {
        val loadedFirstSeen = parseFirstSeenJson(firstSeenJson)
        val rebuiltFirstSeen = SnippetManager.rebuildSnippetFirstSeenTimes(photos)
        return rebuiltFirstSeen.mapValues { (snippet, rebuiltTime) ->
            loadedFirstSeen[snippet] ?: rebuiltTime
        }
    }

    private fun parseFirstSeenJson(jsonStr: String): Map<String, Long> {
        if (jsonStr.isBlank() || jsonStr == "{}") return emptyMap()
        return try {
            json.decodeFromString<Map<String, Long>>(jsonStr)
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun computeStats(
        photos: List<Photo>,
        firstSeenMap: Map<String, Long>
    ): StatsUiState {
        if (photos.isEmpty()) {
            return StatsUiState()
        }

        val cal = Calendar.getInstance()
        val currentYear = cal.get(Calendar.YEAR)
        val currentMonth = cal.get(Calendar.MONTH)
        val today = Day(currentYear, cal.get(Calendar.DAY_OF_YEAR))

        val uniqueSnippets = HashSet<String>()
        val snippetCounts = LinkedHashMap<String, Int>()
        val snippetCountsThisMonth = LinkedHashMap<String, Int>()
        val photoDaysSet = HashSet<Day>()
        var halfStarCount = 0
        var fullStarCount = 0
        val locationCounts = LinkedHashMap<String, Int>()
        var photosThisMonthCount = 0

        for (photo in photos) {
            uniqueSnippets.addAll(photo.snippets)
            for (snippet in photo.snippets) {
                snippetCounts[snippet] = (snippetCounts[snippet] ?: 0) + 1
            }

            if (photo.snippets.isNotEmpty()) {
                val snippetTime = if (photo.snippetsAddedTime != 0L) photo.snippetsAddedTime else photo.date
                cal.timeInMillis = snippetTime
                if (cal.get(Calendar.MONTH) == currentMonth && cal.get(Calendar.YEAR) == currentYear) {
                    for (snippet in photo.snippets) {
                        snippetCountsThisMonth[snippet] = (snippetCountsThisMonth[snippet] ?: 0) + 1
                    }
                }
            }

            cal.timeInMillis = photo.date
            val photoYear = cal.get(Calendar.YEAR)
            val photoMonth = cal.get(Calendar.MONTH)
            val photoDay = Day(photoYear, cal.get(Calendar.DAY_OF_YEAR))
            photoDaysSet.add(photoDay)

            if (photoMonth == currentMonth && photoYear == currentYear) {
                photosThisMonthCount++
            }

            when {
                photo.rating >= 4 -> fullStarCount++
                photo.rating in 1..3 -> halfStarCount++
            }

            val loc = photo.locationName?.trim()?.takeIf { it.isNotEmpty() }
            if (!loc.isNullOrEmpty()) {
                locationCounts[loc] = (locationCounts[loc] ?: 0) + 1
            }
        }

        val currentStreakDays = computeCurrentStreak(photoDaysSet, today, cal)
        val longestStreakDays = computeLongestStreak(photoDaysSet, cal)

        val effectiveFirstSeen = firstSeenMap.ifEmpty {
            SnippetManager.rebuildSnippetFirstSeenTimes(photos)
        }
        var newSnippetsThisMonthCount = 0
        for ((_, time) in effectiveFirstSeen) {
            if (time > 0L) {
                cal.timeInMillis = time
                if (cal.get(Calendar.MONTH) == currentMonth && cal.get(Calendar.YEAR) == currentYear) {
                    newSnippetsThisMonthCount++
                }
            }
        }

        val topLocations = locationCounts.entries
            .filter { it.value >= 3 }
            .sortedByDescending { it.value }
            .map { it.key to it.value }

        val mostUsedSnippet = findMostUsedSnippet(snippetCounts)
        val mostUsedSnippetThisMonth = findMostUsedSnippet(snippetCountsThisMonth)

        return StatsUiState(
            totalPhotos = photos.size,
            uniqueSnippetsCount = uniqueSnippets.size,
            mostUsedSnippet = mostUsedSnippet?.first,
            mostUsedSnippetCount = mostUsedSnippet?.second ?: 0,
            currentStreakDays = currentStreakDays,
            photosThisMonthCount = photosThisMonthCount,
            newSnippetsThisMonthCount = newSnippetsThisMonthCount,
            mostUsedSnippetThisMonth = mostUsedSnippetThisMonth?.first,
            mostUsedSnippetThisMonthCount = mostUsedSnippetThisMonth?.second ?: 0,
            longestStreakDays = longestStreakDays,
            halfStarCount = halfStarCount,
            fullStarCount = fullStarCount,
            topLocations = topLocations
        )
    }

    private fun findMostUsedSnippet(counts: Map<String, Int>): Pair<String, Int>? {
        var bestSnippet: String? = null
        var bestCount = 0
        for ((snippet, count) in counts) {
            if (count > bestCount || (count == bestCount && bestSnippet != null && snippet < bestSnippet)) {
                bestSnippet = snippet
                bestCount = count
            }
        }
        return bestSnippet?.let { it to bestCount }
    }

    private fun computeCurrentStreak(photoDaysSet: Set<Day>, today: Day, cal: Calendar): Int {
        if (photoDaysSet.isEmpty()) return 0
        val yesterday = today.previousDay(cal)
        val startDay = when {
            today in photoDaysSet -> today
            yesterday in photoDaysSet -> yesterday
            else -> return 0
        }

        var streak = 0
        var curr: Day? = startDay
        while (curr != null && curr in photoDaysSet) {
            streak += 1
            curr = curr.previousDay(cal)
        }
        return streak
    }

    private fun computeLongestStreak(photoDaysSet: Set<Day>, cal: Calendar): Int {
        if (photoDaysSet.isEmpty()) return 0
        val daysList = photoDaysSet.sorted()
        var maxStreak = 0
        var currentStreak = 0
        var prevDay: Day? = null

        for (day in daysList) {
            currentStreak = if (prevDay == null || !day.isImmediatelyAfter(prevDay, cal)) {
                1
            } else {
                currentStreak + 1
            }
            if (currentStreak > maxStreak) {
                maxStreak = currentStreak
            }
            prevDay = day
        }
        return maxStreak
    }

    private fun currentDayKey(): Pair<Int, Int> {
        val nowCal = Calendar.getInstance()
        return nowCal.get(Calendar.YEAR) to nowCal.get(Calendar.DAY_OF_YEAR)
    }

    private fun Photo.toStatsKey(): PhotoStatsKey = PhotoStatsKey(
        id = id,
        uriString = uriString,
        date = date,
        snippets = snippets,
        effectiveSnippetsAddedTime = if (snippetsAddedTime != 0L) snippetsAddedTime else date,
        rating = rating,
        locationName = locationName
    )

    private data class PhotoStatsKey(
        val id: String,
        val uriString: String,
        val date: Long,
        val snippets: List<String>,
        val effectiveSnippetsAddedTime: Long,
        val rating: Int,
        val locationName: String?
    )

    private data class Day(val year: Int, val dayOfYear: Int) : Comparable<Day> {
        override fun compareTo(other: Day): Int {
            val y = year.compareTo(other.year)
            return if (y != 0) y else dayOfYear.compareTo(other.dayOfYear)
        }

        fun isImmediatelyAfter(prev: Day, cal: Calendar): Boolean {
            if (year == prev.year) {
                return dayOfYear == prev.dayOfYear + 1
            }
            if (year == prev.year + 1 && dayOfYear == 1) {
                cal.set(Calendar.YEAR, prev.year)
                val daysInPrevYear = cal.getActualMaximum(Calendar.DAY_OF_YEAR)
                return prev.dayOfYear == daysInPrevYear
            }
            return false
        }

        fun previousDay(cal: Calendar): Day {
            return if (dayOfYear > 1) {
                Day(year, dayOfYear - 1)
            } else {
                val prevYear = year - 1
                cal.set(Calendar.YEAR, prevYear)
                val daysInPrevYear = cal.getActualMaximum(Calendar.DAY_OF_YEAR)
                Day(prevYear, daysInPrevYear)
            }
        }
    }

    companion object {
        @Volatile
        private var cachedUiState: StatsUiState? = null

        @Volatile
        private var cachedPhotoKeys: List<PhotoStatsKey>? = null

        @Volatile
        private var cachedFirstSeenMap: Map<String, Long>? = null

        @Volatile
        private var cachedDayKey: Pair<Int, Int>? = null

        @Volatile
        private var cachedWithFullExif: Boolean = false
    }
}
