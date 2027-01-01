package com.android.snippets.data.preferences

import android.content.Context

/**
 * Stores per-photo preference for showing the location name in static (PNG) and live (in-app / MP4) shots.
 */
object ShotLocationPrefs {
    private const val PREFS_NAME = "shot_location_prefs"
    private const val KEY_HIDDEN_IDS = "hidden_location_in_shots_ids"

    fun isLocationShownInShots(context: Context, photoId: String): Boolean {
        if (photoId.isBlank()) return true
        val hidden = getHiddenIds(context)
        return photoId !in hidden
    }

    fun setLocationShownInShots(context: Context, photoId: String, show: Boolean) {
        if (photoId.isBlank()) return
        val hidden = getHiddenIds(context).toMutableSet()
        if (show) {
            hidden.remove(photoId)
        } else {
            hidden.add(photoId)
        }
        setHiddenIds(context, hidden)
    }

    fun getHiddenIds(context: Context): Set<String> {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_HIDDEN_IDS, emptySet())
            ?.toSet()
            ?: emptySet()
    }

    fun setHiddenIds(context: Context, ids: Set<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_HIDDEN_IDS, ids.toSet())
            .apply()
    }
}
