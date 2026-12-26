package com.android.snippets.data.preferences

import android.content.Context

/**
 * Per-photo privacy preferences stored locally without requiring a Room schema migration.
 */
object PhotoPrivacyPrefs {
    private const val PREFS_NAME = "snippets_photo_privacy_prefs"
    private const val KEY_HIDE_LOCATION_IDS = "hide_location_in_public_live_shots_ids"

    fun isLocationShownInPublicLiveShots(context: Context, photoId: String): Boolean {
        if (photoId.isBlank()) return true
        return photoId !in getHiddenLocationPhotoIds(context)
    }

    fun setLocationShownInPublicLiveShots(context: Context, photoId: String, show: Boolean) {
        if (photoId.isBlank()) return
        val hidden = getHiddenLocationPhotoIds(context).toMutableSet()
        if (show) {
            hidden.remove(photoId)
        } else {
            hidden.add(photoId)
        }
        setHiddenLocationPhotoIds(context, hidden)
    }

    fun getHiddenLocationPhotoIds(context: Context): Set<String> {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_HIDE_LOCATION_IDS, emptySet())
            .orEmpty()
            .toSet()
    }

    fun setHiddenLocationPhotoIds(context: Context, ids: Set<String>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_HIDE_LOCATION_IDS, ids)
            .apply()
    }
}
