package com.android.snippets.ui.util

import com.android.snippets.model.Photo

object LocationUtils {

    fun buildUniqueLocations(photos: List<Photo>): List<String> {
        val counts = mutableMapOf<String, Int>()
        val firstDisplay = mutableMapOf<String, String>()
        photos.forEach { p ->
            val clean = p.locationName?.trim()?.takeIf { it.isNotBlank() } ?: return@forEach
            val key = clean.lowercase()
            firstDisplay.putIfAbsent(key, clean)
            counts[key] = (counts[key] ?: 0) + 1
        }

        return counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { it.key }
            )
            .mapNotNull { firstDisplay[it.key] }
    }
}
