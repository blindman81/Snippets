package com.android.snippets.data.repository

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID

@Serializable
data class GroupMember(
    val id: String,
    val name: String,
    val isOwner: Boolean = false
)

@Serializable
data class GroupItem(
    val id: String,
    val name: String,
    val isPublic: Boolean = false,
    val photoUri: String = "",
    val emoji: String = "",
    val selectedBox: String? = null,
    val ownerUid: String? = null,
    val regionId: String = defaultRegionId(),
    val lastActivityTime: Long = 0L,
    val newPhotosCount: Int = 0,
    val notificationsEnabled: Boolean = true,
    val members: List<GroupMember> = emptyList()
)

fun defaultRegionId(): String {
    val locale = Locale.getDefault()
    return locale.displayCountry.trim().ifBlank {
        locale.country.trim().ifBlank { "Global" }
    }
}

object GroupStore {
    private const val TAG = "GroupStore"
    private const val PREFS_NAME = "snippets_groups_prefs"
    private const val KEY_GROUPS_JSON = "groups_json"
    private const val KEY_JOINED_HISTORY_JSON = "joined_group_history_json"
    private const val KEY_VIEWED_HISTORY_JSON = "viewed_group_history_json"
    private const val KEY_HIDDEN_PHOTO_IDS = "hidden_from_groups_photo_ids"
    private const val GROUPS_COLLECTION = "groups"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun isFirebaseInitialized(): Boolean = try {
        FirebaseApp.getInstance()
        true
    } catch (_: IllegalStateException) {
        false
    }

    fun loadGroups(context: Context): List<GroupItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_GROUPS_JSON, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<GroupItem>>(raw)
        }.getOrDefault(emptyList())
    }

    fun saveGroups(context: Context, groups: List<GroupItem>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GROUPS_JSON, json.encodeToString(groups))
            .apply()
    }

    fun addGroup(context: Context, ownerName: String = "You"): List<GroupItem> {
        val current = loadGroups(context)
        val nextNumber = current.size + 1
        val resolvedOwner = ownerName.trim().ifBlank { "You" }
        val uid = if (isFirebaseInitialized()) FirebaseAuth.getInstance().currentUser?.uid else null
        val newGroup = GroupItem(
            id = "group_${UUID.randomUUID()}",
            name = "Group $nextNumber",
            isPublic = false,
            ownerUid = uid,
            regionId = defaultRegionId(),
            lastActivityTime = System.currentTimeMillis(),
            newPhotosCount = 0,
            members = listOf(GroupMember(id = uid ?: "owner_self", name = resolvedOwner, isOwner = true))
        )
        val updated = current + newGroup
        saveGroups(context, updated)
        return updated
    }

    fun renameGroup(context: Context, groupId: String, newName: String): List<GroupItem> {
        val trimmed = newName.trim()
        val current = loadGroups(context)
        if (trimmed.isBlank()) return current
        val now = System.currentTimeMillis()
        val updated = current.map {
            if (it.id == groupId) it.copy(name = trimmed, lastActivityTime = now) else it
        }
        saveGroups(context, updated)
        updated.find { it.id == groupId }?.let { syncGroupToFirestore(it) }
        return updated
    }

    fun updateGroupPhoto(context: Context, groupId: String, photoUri: String): List<GroupItem> {
        val current = loadGroups(context)
        val now = System.currentTimeMillis()
        val updated = current.map {
            if (it.id == groupId) it.copy(photoUri = photoUri, emoji = "", lastActivityTime = now) else it
        }
        saveGroups(context, updated)
        updated.find { it.id == groupId }?.let { syncGroupToFirestore(it) }
        return updated
    }

    fun updateGroupEmoji(context: Context, groupId: String, emoji: String): List<GroupItem> {
        val current = loadGroups(context)
        val now = System.currentTimeMillis()
        val updated = current.map {
            if (it.id == groupId) it.copy(emoji = emoji.trim(), photoUri = "", lastActivityTime = now) else it
        }
        saveGroups(context, updated)
        updated.find { it.id == groupId }?.let { syncGroupToFirestore(it) }
        return updated
    }

    fun removeGroupPhoto(context: Context, groupId: String): List<GroupItem> {
        val current = loadGroups(context)
        val now = System.currentTimeMillis()
        val updated = current.map {
            if (it.id == groupId) it.copy(photoUri = "", emoji = "", lastActivityTime = now) else it
        }
        saveGroups(context, updated)
        updated.find { it.id == groupId }?.let { syncGroupToFirestore(it) }
        return updated
    }

    fun getHiddenFromGroupsPhotoIds(context: Context): Set<String> {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_HIDDEN_PHOTO_IDS, emptySet())
            .orEmpty()
            .toSet()
    }

    fun setHiddenFromGroupsPhotoIds(context: Context, ids: Set<String>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_HIDDEN_PHOTO_IDS, ids)
            .apply()
    }

    fun isPhotoShownInGroups(context: Context, photoId: String): Boolean {
        return photoId !in getHiddenFromGroupsPhotoIds(context)
    }

    fun togglePhotoShownInGroups(context: Context, photoId: String): Boolean {
        val hidden = getHiddenFromGroupsPhotoIds(context).toMutableSet()
        val nowShown = if (photoId in hidden) {
            hidden.remove(photoId)
            true
        } else {
            hidden.add(photoId)
            false
        }
        setHiddenFromGroupsPhotoIds(context, hidden)
        return nowShown
    }

    fun toggleGroupPublic(context: Context, groupId: String): List<GroupItem> {
        val current = loadGroups(context)
        val updated = current.map { if (it.id == groupId) it.copy(isPublic = !it.isPublic) else it }
        saveGroups(context, updated)
        updated.find { it.id == groupId }?.let { syncGroupToFirestore(it) }
        return updated
    }

    fun toggleGroupNotifications(context: Context, groupId: String): List<GroupItem> {
        val current = loadGroups(context)
        val updated = current.map {
            if (it.id == groupId) it.copy(notificationsEnabled = !it.notificationsEnabled) else it
        }
        saveGroups(context, updated)
        return updated
    }

    fun updateSelectedBox(context: Context, groupId: String, box: String?): List<GroupItem> {
        val current = loadGroups(context)
        val now = System.currentTimeMillis()
        val updated = current.map {
            if (it.id == groupId) it.copy(selectedBox = box, lastActivityTime = now) else it
        }
        saveGroups(context, updated)
        return updated
    }

    fun loadJoinedHistory(context: Context): List<GroupItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_JOINED_HISTORY_JSON, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<GroupItem>>(raw)
        }.getOrDefault(emptyList())
    }

    fun loadViewedHistory(context: Context): List<GroupItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_VIEWED_HISTORY_JSON, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<GroupItem>>(raw)
        }.getOrDefault(emptyList())
    }

    fun saveJoinedHistory(context: Context, groups: List<GroupItem>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JOINED_HISTORY_JSON, json.encodeToString(groups))
            .apply()
    }

    fun saveViewedHistory(context: Context, groups: List<GroupItem>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VIEWED_HISTORY_JSON, json.encodeToString(groups))
            .apply()
    }

    fun recordJoinedGroup(context: Context, group: GroupItem) {
        val current = loadJoinedHistory(context).filterNot { it.id == group.id }
        val updated = listOf(group) + current
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JOINED_HISTORY_JSON, json.encodeToString(updated))
            .apply()
    }

    fun recordViewedGroup(context: Context, group: GroupItem) {
        val current = loadViewedHistory(context).filterNot { it.id == group.id }
        val updated = listOf(group) + current
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VIEWED_HISTORY_JSON, json.encodeToString(updated))
            .apply()
    }

    fun markGroupOpened(context: Context, groupId: String): List<GroupItem> {
        val current = loadGroups(context)
        val target = current.find { it.id == groupId } ?: return current
        recordViewedGroup(context, target)
        if (target.newPhotosCount == 0) return current
        val updated = current.map {
            if (it.id == groupId) it.copy(newPhotosCount = 0) else it
        }
        saveGroups(context, updated)
        return updated
    }

    fun removeMember(context: Context, groupId: String, memberId: String): List<GroupItem> {
        val current = loadGroups(context)
        val updated = current.map { group ->
            if (group.id == groupId) {
                group.copy(members = group.members.filterNot { it.id == memberId && !it.isOwner })
            } else {
                group
            }
        }
        saveGroups(context, updated)
        return updated
    }

    fun deleteGroup(context: Context, groupId: String): List<GroupItem> {
        return deleteGroups(context, setOf(groupId))
    }

    fun deleteGroups(context: Context, groupIds: Set<String>): List<GroupItem> {
        if (groupIds.isEmpty()) return loadGroups(context)
        val current = loadGroups(context)
        val targets = current.filter { it.id in groupIds }
        val updated = current.filterNot { it.id in groupIds }
        saveGroups(context, updated)
        val filteredViewed = loadViewedHistory(context).filterNot { it.id in groupIds }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VIEWED_HISTORY_JSON, json.encodeToString(filteredViewed))
            .apply()
        if (isFirebaseInitialized()) {
            val uid = FirebaseAuth.getInstance().currentUser?.uid
            if (uid != null) {
                val db = FirebaseFirestore.getInstance()
                targets.forEach { target ->
                    if (target.isPublic && (target.ownerUid == null || target.ownerUid == uid)) {
                        db.collection(GROUPS_COLLECTION)
                            .document(target.id)
                            .delete()
                    }
                }
            }
        }
        return updated
    }

    fun getGroupById(context: Context, groupId: String, ownerFallbackName: String = "You"): GroupItem? {
        val group = loadGroups(context).find { it.id == groupId } ?: return null
        if (group.members.isEmpty()) {
            val resolvedOwner = ownerFallbackName.trim().ifBlank { "You" }
            val updated = group.copy(
                members = listOf(GroupMember(id = "owner_self", name = resolvedOwner, isOwner = true))
            )
            val all = loadGroups(context).map { if (it.id == groupId) updated else it }
            saveGroups(context, all)
            return updated
        }
        return group
    }

    fun joinOrGetGroup(context: Context, groupId: String, name: String?): GroupItem {
        val current = loadGroups(context)
        current.find { it.id == groupId }?.let { return it }
        val newGroup = GroupItem(
            id = groupId,
            name = name?.trim()?.takeIf { it.isNotBlank() } ?: "Group ${current.size + 1}",
            isPublic = false,
            members = listOf(GroupMember(id = "owner_remote", name = "Creator", isOwner = true))
        )
        saveGroups(context, current + newGroup)
        recordJoinedGroup(context, newGroup)
        return newGroup
    }

    fun joinPublicGroup(context: Context, publicGroup: GroupItem, memberName: String = "You"): List<GroupItem> {
        val current = loadGroups(context)
        if (current.any { it.id == publicGroup.id }) return current
        val uid = if (isFirebaseInitialized()) FirebaseAuth.getInstance().currentUser?.uid else null
        val newMember = GroupMember(
            id = uid ?: "member_${UUID.randomUUID()}",
            name = memberName.trim().ifBlank { "You" },
            isOwner = false
        )
        val joined = publicGroup.copy(
            members = (publicGroup.members + newMember).distinctBy { it.id }
        )
        val updated = current + joined
        saveGroups(context, updated)
        recordJoinedGroup(context, joined)
        return updated
    }

    fun observeOtherPublicGroups(context: Context): Flow<List<GroupItem>> = callbackFlow {
        if (!isFirebaseInitialized()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val db = FirebaseFirestore.getInstance()

        val registration = db.collection(GROUPS_COLLECTION)
            .whereEqualTo("isPublic", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Failed to observe public groups", error)
                    trySend(emptyList())
                    return@addSnapshotListener
                }

                val groups = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    val isPublic = doc.getBoolean("isPublic") ?: false
                    if (!isPublic) return@mapNotNull null

                    val ownerUid = doc.getString("ownerUid")

                    val name = doc.getString("name")?.trim()?.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    val ownerName = doc.getString("ownerName")?.trim()?.takeIf { it.isNotBlank() }
                        ?: "Owner"

                    GroupItem(
                        id = doc.id,
                        name = name,
                        isPublic = true,
                        photoUri = doc.getString("photoUri").orEmpty(),
                        emoji = doc.getString("emoji").orEmpty(),
                        ownerUid = ownerUid,
                        regionId = doc.getString("regionId")?.trim()?.takeIf { it.isNotBlank() } ?: defaultRegionId(),
                        members = listOf(
                            GroupMember(
                                id = ownerUid ?: "owner_remote",
                                name = ownerName,
                                isOwner = true
                            )
                        )
                    )
                }

                trySend(groups)
            }

        awaitClose { registration.remove() }
    }

    private fun syncGroupToFirestore(group: GroupItem) {
        if (!isFirebaseInitialized()) return
        val auth = FirebaseAuth.getInstance()
        val uid = auth.currentUser?.uid ?: return
        val db = FirebaseFirestore.getInstance()

        if (!group.isPublic) {
            db.collection(GROUPS_COLLECTION).document(group.id).delete()
            return
        }

        val ownerName = group.members.firstOrNull { it.isOwner }?.name ?: "Owner"
        val payload = hashMapOf(
            "name" to group.name,
            "isPublic" to true,
            "emoji" to group.emoji,
            "ownerUid" to (group.ownerUid ?: uid),
            "ownerName" to ownerName,
            "regionId" to group.regionId.ifBlank { defaultRegionId() }
        )
        db.collection(GROUPS_COLLECTION)
            .document(group.id)
            .set(payload, SetOptions.merge())
    }
}
