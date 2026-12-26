package com.android.snippets.logic

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import com.android.snippets.model.Photo
import com.ln.android.snippets.R

data class FinalizeBoxEmojiResult(
    val finalName: String,
    val updatedBoxes: List<String>,
    val updatedIcons: Map<String, String>,
    val updatedPhotos: List<Photo>,
    val photosChanged: Boolean,
    val oldIndex: Int
)

data class DeleteBoxResult(
    val updatedBoxes: List<String>,
    val updatedIcons: Map<String, String>,
    val updatedPhotos: List<Photo>,
    val photosChanged: Boolean,
    val updatedFilters: List<String>,
    val filtersChanged: Boolean
)

object BoxManager {

    fun activeBoxMembership(photo: Photo, userBoxes: List<String> = emptyList()): List<String> {
        return if (userBoxes.isEmpty()) {
            photo.collections.filter { it != "Box" && it != "Home" }
        } else {
            val validBoxes = userBoxes.toSet()
            photo.collections.filter { it in validBoxes && it != "Box" && it != "Home" }
        }.distinct()
    }

    fun canAddPhotoToBox(
        photo: Photo,
        box: String,
        userBoxes: List<String> = emptyList()
    ): Boolean {
        if (box == "Box" || box == "Home") return true
        val activeBoxes = activeBoxMembership(photo, userBoxes)
        return box !in activeBoxes
    }

    fun getBoxDisplayName(
        box: String,
        userBoxes: List<String>,
        boxNames: Map<String, String> = emptyMap()
    ): String {
        if (box == "Box" || box == "Home") {
            val customName = boxNames["Box"]?.trim()?.takeIf { it.isNotBlank() }
                ?: boxNames["Home"]?.trim()?.takeIf { it.isNotBlank() }
            return customName ?: "Box 1"
        }

        val customName = boxNames[box]?.trim()?.takeIf { it.isNotBlank() }
        if (customName != null) return customName

        val match = Regex("^Box (\\d+)$", RegexOption.IGNORE_CASE).find(box.trim())
        if (match != null) {
            val num = match.groupValues[1]
            return "Box $num"
        }

        val idx = userBoxes.indexOf(box)
        return if (idx >= 0) "Box ${idx + 2}" else "Box 2"
    }

    /**
     * Returns a combined identifier encompassing the box's emoji (if any) and display name.
     */
    fun getBoxId(
        box: String,
        userBoxes: List<String> = emptyList(),
        boxIcons: Map<String, String> = emptyMap(),
        boxNames: Map<String, String> = emptyMap()
    ): String {
        val displayName = getBoxDisplayName(box, userBoxes, boxNames)
        val emoji = (boxIcons[box] ?: if (box == "Box" || box == "Home") boxIcons["Box"] ?: boxIcons["Home"] else null)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        return if (emoji != null) "$emoji $displayName" else displayName
    }

    fun generateNextBoxName(userBoxes: List<String>): String {
        val existingNumbers = mutableSetOf<Int>()
        // "Box" is Box 1
        existingNumbers.add(1)
        userBoxes.forEachIndexed { idx, name ->
            val match = Regex("^Box (\\d+)$", RegexOption.IGNORE_CASE).find(name.trim())
            if (match != null) {
                match.groupValues[1].toIntOrNull()?.let { existingNumbers.add(it) }
            } else {
                existingNumbers.add(idx + 2)
            }
        }
        var index = 2
        while (existingNumbers.contains(index)) {
            index++
        }
        return "Box $index"
    }

    /**
     * Resolves the ordered list of user-reorderable boxes (all created boxes)
     * by applying the persisted [boxOrder] while keeping newly created boxes appended and
     * deleted boxes excluded.
     */
    fun computeOrderedBoxes(boxOrder: List<String>, userBoxes: List<String>): List<String> {
        val validUserBoxes = userBoxes
            .filter { it != "Box" && it != "Home" && it != "Box 1" && it != "Favorites" }
            .distinct()
        val validUserBoxSet = validUserBoxes.toSet()

        if (boxOrder.isEmpty()) {
            return validUserBoxes
        }

        val ordered = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        boxOrder.forEach { raw ->
            if (raw in validUserBoxSet && seen.add(raw)) {
                ordered.add(raw)
            }
        }
        validUserBoxes.forEach { box ->
            if (seen.add(box)) {
                ordered.add(box)
            }
        }
        return ordered
    }

    fun finalizeBoxEmoji(
        userBoxes: List<String>,
        boxIcons: Map<String, String>,
        photos: List<Photo>,
        box: String,
        emoji: String
    ): FinalizeBoxEmojiResult? {
        val cleanEmoji = emoji.trim()
        if (cleanEmoji.isBlank()) return null

        if (box == "Box" || box == "Home") {
            return FinalizeBoxEmojiResult(
                finalName = "Box",
                updatedBoxes = userBoxes.filter { it != "Box" && it != "Home" && it != "Box 1" && it != "Favorites" },
                updatedIcons = (boxIcons - "Home") + ("Box" to cleanEmoji),
                updatedPhotos = photos,
                photosChanged = false,
                oldIndex = -1
            )
        }

        val finalName = if (box.isBlank() || !box.matches(Regex("^Box \\d+$", RegexOption.IGNORE_CASE))) {
            val idx = userBoxes.indexOf(box)
            if (idx >= 0) "Box ${idx + 2}" else generateNextBoxName(userBoxes)
        } else {
            box
        }

        val filteredBoxes = userBoxes.filter { it != "Box 1" && it != "Favorites" }
        val oldIndex = filteredBoxes.indexOf(box)
        val updatedBoxes = if (oldIndex != -1) {
            val updated = filteredBoxes.toMutableList()
            updated[oldIndex] = finalName
            updated
        } else if (!filteredBoxes.contains(finalName)) {
            filteredBoxes + finalName
        } else {
            filteredBoxes
        }

        val updatedIcons = (boxIcons - box) + (finalName to cleanEmoji)

        var photosChanged = false
        val updatedPhotos = if (box.isNotBlank() && box != finalName) {
            photos.map { photo ->
                if (photo.collections.contains(box)) {
                    photosChanged = true
                    photo.copy(collections = photo.collections - box + finalName)
                } else photo
            }
        } else {
            photos
        }

        return FinalizeBoxEmojiResult(
            finalName = finalName,
            updatedBoxes = updatedBoxes,
            updatedIcons = updatedIcons,
            updatedPhotos = updatedPhotos,
            photosChanged = photosChanged,
            oldIndex = oldIndex
        )
    }

    fun deleteBox(
        userBoxes: List<String>,
        boxIcons: Map<String, String>,
        photos: List<Photo>,
        selectedFilterSnippets: List<String>,
        box: String
    ): DeleteBoxResult {
        val updatedBoxes = userBoxes.filter { it != box }
        val updatedIcons = boxIcons - box

        var photosChanged = false
        val updatedPhotos = photos.map { photo ->
            if (photo.collections.contains(box)) {
                photosChanged = true
                photo.copy(collections = photo.collections - box)
            } else photo
        }

        val filtersChanged = selectedFilterSnippets.contains(box)
        val updatedFilters = if (filtersChanged) {
            selectedFilterSnippets.filter { it != box }
        } else {
            selectedFilterSnippets
        }

        return DeleteBoxResult(
            updatedBoxes = updatedBoxes,
            updatedIcons = updatedIcons,
            updatedPhotos = updatedPhotos,
            photosChanged = photosChanged,
            updatedFilters = updatedFilters,
            filtersChanged = filtersChanged
        )
    }

    fun assignPhotosToBox(
        photos: List<Photo>,
        selectedPhotoIds: Set<String>,
        box: String,
        userBoxes: List<String> = emptyList(),
        now: Long = System.currentTimeMillis()
    ): List<Photo> {
        return photos.map { photo ->
            if (selectedPhotoIds.contains(photo.id)) {
                if (canAddPhotoToBox(photo, box, userBoxes)) {
                    photo.copy(
                        collections = photo.collections + box,
                        snippetsAddedTime = if (photo.snippetsAddedTime == 0L) now else photo.snippetsAddedTime
                    )
                } else photo
            } else photo
        }
    }

    fun removePhotosFromBox(
        photos: List<Photo>,
        selectedPhotoIds: Set<String>,
        box: String
    ): List<Photo> {
        return photos.map { photo ->
            if (selectedPhotoIds.contains(photo.id)) {
                photo.copy(collections = photo.collections - box)
            } else photo
        }
    }

    fun hasBoxEmoji(box: String, boxIcons: Map<String, String>): Boolean {
        val iconName = if (box == "Box" || box == "Home") {
            boxIcons["Box"] ?: boxIcons["Home"] ?: return false
        } else {
            boxIcons[box] ?: return false
        }
        return iconName.isNotBlank() && iconName.none { it in 'a'..'z' || it in 'A'..'Z' }
    }

    fun getBoxIcon(
        box: String,
        editingBoxEmoji: String?,
        editingEmojiPreview: String?,
        boxIcons: Map<String, String>
    ): Any {

        val normalizedBox = if (box == "Home") "Box" else box
        val iconName = if ((normalizedBox == editingBoxEmoji || (normalizedBox == "Box" && editingBoxEmoji == "Home")) && editingEmojiPreview != null) {
            editingEmojiPreview
        } else if (normalizedBox == "Box") {
            boxIcons["Box"] ?: boxIcons["Home"] ?: ""
        } else {
            boxIcons[box] ?: ""
        }

        return when (iconName) {
            "Landscape" -> Icons.Rounded.Landscape
            "Nature" -> Icons.Rounded.Nature
            "Person" -> Icons.Rounded.Person
            "Group" -> Icons.Rounded.Groups
            "LocalDrink" -> Icons.Rounded.LocalDrink
            "Cookie" -> Icons.Rounded.Cookie
            "Pets" -> Icons.Rounded.Pets
            "Travel" -> Icons.Rounded.Flight
            "Waves" -> Icons.Rounded.Waves
            "Apartment" -> Icons.Rounded.Apartment
            else -> if (iconName.isBlank()) {
                R.drawable.ic_box
            } else if (iconName.none { it in 'a'..'z' || it in 'A'..'Z' }) {
                iconName
            } else {
                R.drawable.ic_box
            }
        }
    }
}
