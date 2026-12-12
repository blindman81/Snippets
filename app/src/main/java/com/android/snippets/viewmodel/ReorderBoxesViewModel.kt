package com.android.snippets.viewmodel

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.android.snippets.data.CollectionEntity
import com.android.snippets.data.preferences.UserPreferencesRepository
import com.android.snippets.data.repository.CollectionRepository
import com.android.snippets.logic.BoxManager
import com.android.snippets.model.ThemePreference
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

@HiltViewModel
class ReorderBoxesViewModel @Inject constructor(
    application: Application,
    private val collectionRepository: CollectionRepository,
    private val userPreferencesRepository: UserPreferencesRepository
) : AndroidViewModel(application) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val saveMutex = Mutex()
    private var pendingSaves = 0

    var themePreference by mutableStateOf(userPreferencesRepository.cachedThemePreference ?: ThemePreference.SYSTEM)
        private set

    var userBoxes by mutableStateOf<List<String>>(emptyList())
        private set

    var boxIcons by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    var boxOrder by mutableStateOf<List<String>>(emptyList())
        private set

    var boxNames by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    var isLoaded by mutableStateOf(false)
        private set

    val orderedBoxes: List<String>
        get() = BoxManager.computeOrderedBoxes(boxOrder, userBoxes)

    init {
        viewModelScope.launch {
            userPreferencesRepository.userPreferencesFlow.collectLatest { prefs ->
                themePreference = when (prefs.themePreference.uppercase()) {
                    "LIGHT" -> ThemePreference.LIGHT
                    "DARK" -> ThemePreference.DARK
                    else -> ThemePreference.SYSTEM
                }
                if (pendingSaves == 0) {
                    boxOrder = if (prefs.boxOrderJson.isNotBlank() && prefs.boxOrderJson != "[]") {
                        try {
                            json.decodeFromString<List<String>>(prefs.boxOrderJson)
                        } catch (_: Exception) {
                            emptyList()
                        }
                    } else {
                        emptyList()
                    }
                    boxNames = if (prefs.boxNamesJson.isNotBlank() && prefs.boxNamesJson != "{}") {
                        try {
                            json.decodeFromString<Map<String, String>>(prefs.boxNamesJson)
                        } catch (_: Exception) {
                            emptyMap()
                        }
                    } else {
                        emptyMap()
                    }
                    val cleanBox1Icon = prefs.box1Icon.trim().takeIf {
                        it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' }
                    }
                    boxIcons = if (cleanBox1Icon != null) {
                        boxIcons + ("Box 1" to cleanBox1Icon) + ("Favorites" to cleanBox1Icon)
                    } else {
                        boxIcons - "Box 1" - "Favorites"
                    }
                }
            }
        }

        viewModelScope.launch {
            collectionRepository.allCollectionsFlow.collectLatest { entities ->
                if (pendingSaves > 0) return@collectLatest
                val sorted = entities.sortedBy { it.orderIndex }
                val mappedNames = mutableListOf<String>()
                val mappedIcons = mutableMapOf<String, String>()

                sorted.forEachIndexed { idx, entity ->
                    val match = Regex("^Box (\\d+)$", RegexOption.IGNORE_CASE).find(entity.name)
                    val boxNum = match?.groupValues?.get(1)?.toIntOrNull()
                    if (entity.name == "Favorites" || entity.name == "Box 1") {
                        entity.icon?.takeIf { it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }
                            ?.let { mappedIcons["Box 1"] = it; mappedIcons["Favorites"] = it }
                    } else if (boxNum != null && boxNum >= 2) {
                        mappedNames.add(entity.name)
                        entity.icon?.takeIf { it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }
                            ?.let { mappedIcons[entity.name] = it }
                    } else {
                        val fallbackName = "Box ${idx + 2}"
                        mappedNames.add(fallbackName)
                        val icon = entity.icon?.takeIf { it.isNotBlank() && it.none { c -> c in 'a'..'z' || c in 'A'..'Z' } }
                            ?: if (entity.name.none { it in 'a'..'z' || it in 'A'..'Z' }) entity.name else ""
                        if (icon.isNotBlank()) {
                            mappedIcons[fallbackName] = icon
                        }
                    }
                }

                val preservedBox1Icon = (boxIcons["Box 1"] ?: boxIcons["Favorites"])?.takeIf { it.isNotBlank() }
                if (preservedBox1Icon != null && !mappedIcons.containsKey("Box 1")) {
                    mappedIcons["Box 1"] = preservedBox1Icon
                    mappedIcons["Favorites"] = preservedBox1Icon
                }

                userBoxes = mappedNames
                boxIcons = mappedIcons
                isLoaded = true
            }
        }
    }

    fun saveBoxOrder(newOrder: List<String>) {
        val cleanedOrder = newOrder.distinct()
        val updatedUserBoxes = cleanedOrder.filter {
            it != "Box" && it != "Library" && it != "Home" && it != "Box 1" && it != "Favorites"
        }
        boxOrder = cleanedOrder
        userBoxes = updatedUserBoxes
        pendingSaves++

        viewModelScope.launch(Dispatchers.IO) {
            withContext(NonCancellable) {
                saveMutex.withLock {
                    try {
                        userPreferencesRepository.updateBoxOrderJson(json.encodeToString(cleanedOrder))
                        val currentCols = collectionRepository.getAllCollections()
                        val validSet = updatedUserBoxes.toSet()
                        val deleted = currentCols.filter { it.name !in validSet }
                        deleted.forEach { collectionRepository.deleteCollection(it) }
                        if (updatedUserBoxes.isNotEmpty()) {
                            collectionRepository.insertCollections(
                                updatedUserBoxes.mapIndexed { idx, name ->
                                    val existing = currentCols.find { it.name == name }
                                    CollectionEntity(
                                        name = name,
                                        icon = boxIcons[name] ?: existing?.icon,
                                        orderIndex = idx,
                                        isPinned = existing?.isPinned ?: false
                                    )
                                }
                            )
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    } finally {
                        withContext(Dispatchers.Main) {
                            pendingSaves = (pendingSaves - 1).coerceAtLeast(0)
                        }
                    }
                }
            }
        }
    }
}
