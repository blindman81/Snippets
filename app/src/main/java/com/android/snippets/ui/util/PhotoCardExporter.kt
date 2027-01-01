package com.android.snippets.ui.util

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.widget.Toast
import com.android.snippets.data.preferences.ShotLocationPrefs
import com.android.snippets.model.Photo
import java.util.ArrayList

enum class ExportFormat {
    PNG,
    MP4
}

object PhotoCardExporter {

    suspend fun downloadPhotoCard(
        context: Context,
        photo: Photo,
        pureSnippets: List<String>,
        isDark: Boolean,
        bgColor: Int,
        format: ExportFormat = ExportFormat.PNG
    ): Boolean {
        val locationText = if (ShotLocationPrefs.isLocationShownInShots(context, photo.id)) {
            photo.locationName?.trim()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val success = when (format) {
            ExportFormat.PNG -> PNGMediaSaver.saveStaticShotToGallery(
                context = context,
                photo = photo,
                snippets = pureSnippets,
                isDark = isDark,
                bgColor = bgColor,
                showTime = true,
                locationText = locationText
            )
            ExportFormat.MP4 -> MP4MediaSaver.saveLiveShotToGallery(
                context = context,
                photo = photo,
                snippets = pureSnippets,
                bgColor = bgColor,
                showTime = true,
                locationText = locationText
            )
        }
        if (success) {
            val label = if (format == ExportFormat.MP4) "Saved Live Shot to Gallery" else "Downloaded to Gallery"
            Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
        } else if (format == ExportFormat.MP4) {
            Toast.makeText(context, "Failed to save Live Shot MP4", Toast.LENGTH_SHORT).show()
        }
        return success
    }

    suspend fun sharePhotoCard(
        context: Context,
        photo: Photo,
        pureSnippets: List<String>,
        isDark: Boolean,
        bgColor: Int,
        format: ExportFormat = ExportFormat.PNG
    ) {
        val locationText = if (ShotLocationPrefs.isLocationShownInShots(context, photo.id)) {
            photo.locationName?.trim()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val uri = when (format) {
            ExportFormat.PNG -> PNGMediaSaver.getShareableStaticShotUri(
                context = context,
                photo = photo,
                snippets = pureSnippets,
                isDark = isDark,
                bgColor = bgColor,
                showTime = true,
                locationText = locationText
            )
            ExportFormat.MP4 -> MP4MediaSaver.getShareableLiveShotUri(
                context = context,
                photo = photo,
                snippets = pureSnippets,
                bgColor = bgColor,
                showTime = true,
                locationText = locationText
            )
        }
        if (uri != null) {
            val mimeType = if (format == ExportFormat.MP4) "video/mp4" else "image/png"
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            launchShareChooser(context, intent)
        } else if (format == ExportFormat.MP4) {
            Toast.makeText(context, "Failed to share Live Shot MP4", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun shareMultipleCards(
        context: Context,
        photosToShare: List<Pair<Photo, List<String>>>,
        isDark: Boolean,
        format: ExportFormat = ExportFormat.PNG
    ): Boolean {
        if (photosToShare.isEmpty()) return false

        Toast.makeText(context, "Preparing shared snippets...", Toast.LENGTH_SHORT).show()
        val uris = mutableListOf<Uri>()

        for ((photo, pureSnippets) in photosToShare) {
            val locationText = if (ShotLocationPrefs.isLocationShownInShots(context, photo.id)) {
                photo.locationName?.trim()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            val uri = when (format) {
                ExportFormat.PNG -> PNGMediaSaver.getShareableStaticShotUri(
                    context = context,
                    photo = photo,
                    snippets = pureSnippets,
                    isDark = isDark,
                    bgColor = if (isDark) Color.BLACK else Color.WHITE,
                    showTime = true,
                    locationText = locationText
                )
                ExportFormat.MP4 -> MP4MediaSaver.getShareableLiveShotUri(
                    context = context,
                    photo = photo,
                    snippets = pureSnippets,
                    bgColor = if (isDark) Color.BLACK else Color.WHITE,
                    showTime = true,
                    locationText = locationText
                )
            }
            if (uri != null) {
                uris.add(uri)
            }
        }

        if (uris.isNotEmpty()) {
            val mimeType = if (format == ExportFormat.MP4) "video/mp4" else "image/png"
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    clipData = ClipData.newRawUri("", uris.first())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = mimeType
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                    val clipData = ClipData.newRawUri("", uris.first())
                    for (i in 1 until uris.size) {
                        clipData.addItem(ClipData.Item(uris[i]))
                    }
                    this.clipData = clipData
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            launchShareChooser(context, intent)
            return true
        }
        if (format == ExportFormat.MP4) {
            Toast.makeText(context, "Failed to share Live Shot MP4", Toast.LENGTH_SHORT).show()
        }
        return false
    }

    private fun launchShareChooser(context: Context, intent: Intent) {
        val chooser = Intent.createChooser(intent, "Share Snippets").apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Unable to open share sheet", Toast.LENGTH_SHORT).show()
        }
    }
}
