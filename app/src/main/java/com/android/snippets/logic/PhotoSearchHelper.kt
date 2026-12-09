package com.android.snippets.logic

import com.android.snippets.model.Photo
import com.android.snippets.ui.util.LocationUtils
import com.android.snippets.viewmodel.PhotoSortType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object PhotoSearchHelper {

    private val groupDateFormat = ThreadLocal.withInitial { SimpleDateFormat("EEE, d MMM", Locale.getDefault()) }
    private val weekDateFormat = ThreadLocal.withInitial { SimpleDateFormat("'Week' w, yyyy", Locale.getDefault()) }
    private val monthDateFormat = ThreadLocal.withInitial { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    private val yearDateFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy", Locale.getDefault()) }
    private val dayOfWeekFormat = ThreadLocal.withInitial { SimpleDateFormat("EEEE", Locale.getDefault()) }
    private val shortDayOfWeekFormat = ThreadLocal.withInitial { SimpleDateFormat("EEE", Locale.getDefault()) }
    private val fullMonthOnlyFormat = ThreadLocal.withInitial { SimpleDateFormat("MMMM", Locale.getDefault()) }
    private val shortMonthOnlyFormat = ThreadLocal.withInitial { SimpleDateFormat("MMM", Locale.getDefault()) }
    private val calendarThreadLocal = ThreadLocal.withInitial { Calendar.getInstance() }

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val DAY_OR_ORDINAL_REGEX = Regex("^(\\d{1,2})(?:st|nd|rd|th)?$", RegexOption.IGNORE_CASE)

    private data class FormattedPhotoDate(
        val dayOfMonth: Int,
        val year: String,
        val dayName: String,
        val shortDayName: String,
        val fullMonthName: String,
        val shortMonthName: String,
        val monthYearName: String,
        val weekName: String,
        val fullDate: String
    )

    fun matchesTab(photo: Photo, tab: String, boxIcons: Map<String, String> = emptyMap()): Boolean = when (tab) {
        "Box", "Home" -> true
        "Box 1", "Favorites" -> photo.isFavorite || (photo.collections.contains("Box 1") && photo.isFavorite) || photo.collections.contains("Favorites")
        else -> {
            val emoji = boxIcons[tab]?.takeIf { it.isNotBlank() }
            photo.collections.contains(tab) ||
                (emoji != null && photo.collections.contains(emoji)) ||
                (tab == "Box 2" && photo.collections.contains("Box 1") && !photo.isFavorite)
        }
    }

    fun filterPhotosByTab(photos: List<Photo>, tab: String, boxIcons: Map<String, String> = emptyMap()): List<Photo> {
        if (tab == "Box" || tab == "Home") return photos
        return photos.filter { matchesTab(it, tab, boxIcons) }
    }

    fun filterPhotos(
        photos: List<Photo>,
        parsed: ParsedSearchQuery,
        selectedFilterSnippets: List<String>,
        locationNameMap: Map<String, String> = emptyMap(),
        tab: String? = null,
        boxIcons: Map<String, String> = emptyMap(),
        boxNames: Map<String, String> = emptyMap(),
        userBoxes: List<String> = emptyList()
    ): List<Photo> {
        val baseList = if (tab != null && tab != "Box" && tab != "Home") {
            photos.filter { matchesTab(it, tab, boxIcons) }
        } else {
            photos
        }

        val textTokens = parsed.textTokens
        val directives = parsed.directives
        val hasSearchCriteria = textTokens.isNotEmpty() || directives.isNotEmpty()

        if (!hasSearchCriteria && selectedFilterSnippets.isEmpty()) {
            return baseList
        }

        val preparedTokens = textTokens.map { part ->
            val trimmed = part.trim()
            part to if (trimmed.isEmpty()) emptyList() else trimmed.split(WHITESPACE_REGEX)
        }

        return baseList.filter { photo ->
            var formattedDate: FormattedPhotoDate? = null

            // 1. Text criteria: All textTokens must match (AND logic)
            val matchesText = preparedTokens.isEmpty() || preparedTokens.all { (part, words) ->
                val isLocationQuery = part.startsWith("location:", ignoreCase = true) ||
                        part.startsWith("loc:", ignoreCase = true) ||
                        part.startsWith("place:", ignoreCase = true)
                val searchTerm = if (isLocationQuery) {
                    part.substringAfter(':').trim()
                } else {
                    part
                }

                val locCandidates = listOfNotNull(
                    photo.locationName?.trim()?.takeIf { it.isNotBlank() },
                    photo.locationLink?.let { locationNameMap[it]?.trim()?.takeIf { name -> name.isNotBlank() } },
                    photo.locationLink?.let { LocationUtils.extractPlaceNameFromLink(it)?.trim()?.takeIf { name -> name.isNotBlank() } },
                    photo.locationLink?.trim()?.takeIf { !it.startsWith("http://", ignoreCase = true) && !it.startsWith("https://", ignoreCase = true) && it.isNotBlank() }
                )

                val matchesLocation = if (isLocationQuery && searchTerm.isEmpty()) {
                    locCandidates.isNotEmpty()
                } else {
                    locCandidates.any { loc ->
                        loc.contains(searchTerm, ignoreCase = true) ||
                        LocationUtils.cleanLocationName(loc).contains(searchTerm, ignoreCase = true)
                    }
                }

                if (isLocationQuery) {
                    matchesLocation
                } else {
                    val isNegationQuery = part.startsWith("not ", ignoreCase = true) || part.equals("not", ignoreCase = true)
                    val activeCollections = if (userBoxes.isEmpty()) {
                        photo.collections
                    } else {
                        photo.collections.filter { it in userBoxes }
                    }
                    val customMainBoxName = boxNames["Box"]?.trim()?.takeIf { it.isNotBlank() }
                        ?: boxNames["Home"]?.trim()?.takeIf { it.isNotBlank() }
                    val matchesBoxName = activeCollections.any { col ->
                        BoxManager.getBoxDisplayName(col, userBoxes, boxNames).contains(part, ignoreCase = true)
                    } || (photo.isFavorite && BoxManager.getBoxDisplayName("Box 1", userBoxes, boxNames).contains(part, ignoreCase = true)) ||
                        (customMainBoxName?.contains(part, ignoreCase = true) == true)

                    photo.snippets.any { s ->
                        val index = s.indexOf(part, ignoreCase = true)
                        if (index == -1) return@any false

                        val isPrecededByNot = s.startsWith("not ", ignoreCase = true) && !isNegationQuery
                        !isPrecededByNot
                    } ||
                    matchesBoxName ||
                    (photo.name?.contains(part, ignoreCase = true) == true) ||
                    matchesLocation ||
                    run {
                        val photoDate = formattedDate ?: formatPhotoDate(photo.date).also { formattedDate = it }
                        matchesDateQuery(part, words, photoDate)
                    }
                }
            }

            // 2. Directives criteria: All directives must match (AND logic)
            val matchesDirectives = directives.all { directive ->
                when (directive) {
                    is SearchDirective.Old, is SearchDirective.New -> true
                    is SearchDirective.MostSnippets, is SearchDirective.LeastSnippets, is SearchDirective.Snippets -> photo.snippets.isNotEmpty()
                    is SearchDirective.SnippetCount -> photo.snippets.size == directive.count
                    is SearchDirective.MostStars, is SearchDirective.LeastStars, is SearchDirective.Stars -> photo.rating > 0
                    is SearchDirective.StarRating -> photo.rating == directive.rating
                }
            }

            val matchesSearch = hasSearchCriteria && matchesText && matchesDirectives

            val matchesChips = selectedFilterSnippets.isNotEmpty() && selectedFilterSnippets.any { chip ->
                photo.snippets.any { it.equals(chip, ignoreCase = true) }
            }

            if (hasSearchCriteria && selectedFilterSnippets.isNotEmpty()) {
                matchesSearch || matchesChips
            } else if (hasSearchCriteria) {
                matchesSearch
            } else {
                matchesChips
            }
        }
    }

    fun sortPhotos(baseList: List<Photo>, sort: PhotoSortType): List<Photo> {
        return when (sort) {
            PhotoSortType.DateNewest -> baseList.sortedByDescending { it.date }
            PhotoSortType.DateOldest -> baseList.sortedBy { it.date }
            PhotoSortType.MostSnippets -> baseList.sortedWith(compareByDescending<Photo> { it.snippets.size }.thenByDescending { it.date })
            PhotoSortType.LeastSnippets -> baseList.sortedWith(compareBy<Photo> { it.snippets.size }.thenByDescending { it.date })
            PhotoSortType.MostStarred -> baseList.sortedWith(compareByDescending<Photo> { it.rating }.thenByDescending { it.date })
            PhotoSortType.LeastStarred -> baseList.sortedWith(compareBy<Photo> { it.rating }.thenByDescending { it.date })
        }
    }

    private fun formatPhotoDate(timestamp: Long): FormattedPhotoDate {
        val dateObj = Date(timestamp)
        val cal = calendarThreadLocal.get()!!.apply { time = dateObj }
        return FormattedPhotoDate(
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
            year = yearDateFormat.get()?.format(dateObj) ?: "",
            dayName = dayOfWeekFormat.get()?.format(dateObj) ?: "",
            shortDayName = shortDayOfWeekFormat.get()?.format(dateObj)?.trimEnd('.') ?: "",
            fullMonthName = fullMonthOnlyFormat.get()?.format(dateObj) ?: "",
            shortMonthName = shortMonthOnlyFormat.get()?.format(dateObj)?.trimEnd('.') ?: "",
            monthYearName = monthDateFormat.get()?.format(dateObj) ?: "",
            weekName = weekDateFormat.get()?.format(dateObj) ?: "",
            fullDate = groupDateFormat.get()?.format(dateObj) ?: ""
        )
    }

    private fun matchesDateQuery(part: String, words: List<String>, photoDate: FormattedPhotoDate): Boolean {
        if (words.isEmpty()) return false
        if (words.size >= 2 && matchesMultiWordDate(words, photoDate)) {
            return true
        }

        val normalizedQuery = if (words.size >= 2) words.joinToString(" ") else part
        val matchesFullDate = if (words.size >= 2 && normalizedQuery.first().isDigit()) {
            containsWithLeadingNonDigit(photoDate.fullDate, normalizedQuery)
        } else {
            photoDate.fullDate.contains(part, ignoreCase = true)
        }

        return photoDate.dayName.contains(part, ignoreCase = true) ||
            photoDate.monthYearName.contains(part, ignoreCase = true) ||
            photoDate.year.contains(part, ignoreCase = true) ||
            photoDate.weekName.contains(part, ignoreCase = true) ||
            matchesFullDate
    }

    /**
     * Matches multi-word date queries in any order (e.g. "May 7", "7 May", "May 7th",
     * "January 7 2026", "Thu May 7") against distinct date components of [photoDate].
     */
    private fun matchesMultiWordDate(words: List<String>, photoDate: FormattedPhotoDate): Boolean {
        var matchedMonth = false
        var matchedDay = false
        var matchedYear = false
        var matchedWeekday = false

        for (rawWord in words) {
            val word = rawWord.trimEnd('.')
            if (word.isEmpty()) return false

            val dayMatch = DAY_OR_ORDINAL_REGEX.matchEntire(word)
            if (dayMatch != null) {
                val day = dayMatch.groupValues[1].toIntOrNull() ?: return false
                if (day !in 1..31 || matchedDay || day != photoDate.dayOfMonth) return false
                matchedDay = true
                continue
            }

            if (word.all { it.isDigit() }) {
                val matchesYear = when (word.length) {
                    4 -> photoDate.year == word
                    3 -> photoDate.year.startsWith(word)
                    else -> false
                }
                if (matchedYear || !matchesYear) return false
                matchedYear = true
                continue
            }

            if (!matchedMonth && matchesNamePrefix(word, photoDate.fullMonthName, photoDate.shortMonthName)) {
                matchedMonth = true
            } else if (!matchedWeekday && matchesNamePrefix(word, photoDate.dayName, photoDate.shortDayName)) {
                matchedWeekday = true
            } else {
                return false
            }
        }

        return true
    }

    private fun matchesNamePrefix(query: String, fullName: String, shortName: String): Boolean {
        val minLength = minOf(3, fullName.length)
        if (minLength == 0 || query.length < minLength) return false
        return fullName.startsWith(query, ignoreCase = true) ||
            (shortName.isNotEmpty() && shortName.startsWith(query, ignoreCase = true))
    }

    private fun containsWithLeadingNonDigit(text: String, query: String): Boolean {
        var startIndex = 0
        while (startIndex <= text.length - query.length) {
            val idx = text.indexOf(query, startIndex, ignoreCase = true)
            if (idx == -1) return false
            if (idx == 0 || !text[idx - 1].isDigit()) return true
            startIndex = idx + 1
        }
        return false
    }
}
