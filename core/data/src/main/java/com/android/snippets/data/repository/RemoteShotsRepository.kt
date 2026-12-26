package com.android.snippets.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.android.snippets.data.preferences.PhotoPrivacyPrefs
import com.android.snippets.model.Photo
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface RemoteShotsRepository {
    suspend fun ensureSignedIn(): String?
    fun observeOtherUsersLiveShots(): Flow<List<Photo>>
    fun observeMyShotLikes(): Flow<Map<String, Int>>
    suspend fun isShotLikedByMe(shotId: String): Boolean
    suspend fun toggleLike(shotId: String): Result<Boolean>
    suspend fun publishShot(photo: Photo): Result<Unit>
    suspend fun unpublishShot(photoId: String): Result<Unit>
}

@Singleton
class FirebaseRemoteShotsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) : RemoteShotsRepository {

    private val isFirebaseInitialized: Boolean
        get() = try {
            FirebaseApp.getInstance()
            true
        } catch (_: IllegalStateException) {
            false
        }

    private val auth: FirebaseAuth?
        get() = if (isFirebaseInitialized) FirebaseAuth.getInstance() else null

    private val firestore: FirebaseFirestore?
        get() = if (isFirebaseInitialized) FirebaseFirestore.getInstance() else null

    override suspend fun ensureSignedIn(): String? {
        val firebaseAuth = auth ?: return null
        firebaseAuth.currentUser?.uid?.let { return it }
        return try {
            firebaseAuth.signInAnonymously().awaitResult().user?.uid
        } catch (e: Exception) {
            Log.w(TAG, "Anonymous sign-in failed", e)
            null
        }
    }

    override fun observeOtherUsersLiveShots(): Flow<List<Photo>> = callbackFlow {
        val db = firestore
        if (db == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val currentUid = ensureSignedIn()

        val registration = db.collection(SHOTS_COLLECTION)
            .whereEqualTo(FIELD_IS_PUBLIC, true)
            .orderBy(FIELD_DATE, Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Failed to listen for live shots", error)
                    trySend(emptyList())
                    return@addSnapshotListener
                }

                val shots = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    val ownerUid = doc.getString(FIELD_OWNER_UID)
                    if (currentUid != null && ownerUid == currentUid) {
                        return@mapNotNull null
                    }

                    val imageUrl = doc.getString(FIELD_IMAGE_URL).orEmpty()
                    val name = doc.getString(FIELD_NAME)
                    val snippets = (doc.get(FIELD_SNIPPETS) as? List<*>)
                        ?.filterIsInstance<String>()
                        .orEmpty()
                    val boxIds = (doc.get(FIELD_BOX_IDS) as? List<*>)
                        ?.filterIsInstance<String>()
                        .orEmpty()
                    if (imageUrl.isBlank() || name.isNullOrBlank() || snippets.isEmpty()) {
                        return@mapNotNull null
                    }

                    Photo(
                        id = doc.id,
                        uriString = imageUrl,
                        date = doc.getLong(FIELD_DATE) ?: 0L,
                        snippets = snippets,
                        collections = boxIds,
                        widthPx = (doc.getLong(FIELD_WIDTH_PX) ?: 0L).toInt(),
                        heightPx = (doc.getLong(FIELD_HEIGHT_PX) ?: 0L).toInt(),
                        isPublic = doc.getBoolean(FIELD_IS_PUBLIC) ?: true,
                        locationName = doc.getString(FIELD_LOCATION_NAME),
                        rating = (doc.getLong(FIELD_RATING) ?: 0L).toInt(),
                        name = name
                    )
                }

                trySend(shots)
            }

        awaitClose { registration.remove() }
    }

    override fun observeMyShotLikes(): Flow<Map<String, Int>> = callbackFlow {
        val db = firestore
        if (db == null) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }

        val currentUid = ensureSignedIn()
        if (currentUid == null) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }

        val registration = db.collection(SHOTS_COLLECTION)
            .whereEqualTo(FIELD_OWNER_UID, currentUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Failed to listen for shot likes", error)
                    return@addSnapshotListener
                }
                val counts = snapshot?.documents.orEmpty().associate { doc ->
                    doc.id to (doc.getLong(FIELD_LIKES_COUNT) ?: 0L).toInt().coerceAtLeast(0)
                }
                trySend(counts)
            }

        awaitClose { registration.remove() }
    }

    override suspend fun isShotLikedByMe(shotId: String): Boolean {
        val db = firestore ?: return false
        val uid = ensureSignedIn() ?: return false
        return runCatching {
            db.collection(SHOTS_COLLECTION)
                .document(shotId)
                .collection(LIKES_SUBCOLLECTION)
                .document(uid)
                .get()
                .awaitResult()
                .exists()
        }.getOrDefault(false)
    }

    override suspend fun toggleLike(shotId: String): Result<Boolean> = runCatching {
        val db = checkNotNull(firestore) { "Firebase is not configured yet" }
        val uid = checkNotNull(ensureSignedIn()) { "Failed to sign in anonymously" }

        val shotRef = db.collection(SHOTS_COLLECTION).document(shotId)
        val likeRef = shotRef.collection(LIKES_SUBCOLLECTION).document(uid)

        db.runTransaction { transaction ->
            val shotSnap = transaction.get(shotRef)
            val likeSnap = transaction.get(likeRef)
            val currentCount = (shotSnap.getLong(FIELD_LIKES_COUNT) ?: 0L).toInt()
            if (likeSnap.exists()) {
                transaction.delete(likeRef)
                transaction.update(shotRef, FIELD_LIKES_COUNT, (currentCount - 1).coerceAtLeast(0))
                false
            } else {
                transaction.set(likeRef, hashMapOf("createdAt" to System.currentTimeMillis()))
                transaction.update(shotRef, FIELD_LIKES_COUNT, currentCount + 1)
                true
            }
        }.awaitResult()
    }

    override suspend fun publishShot(photo: Photo): Result<Unit> = runCatching {
        val db = checkNotNull(firestore) { "Firebase is not configured yet" }
        val uid = checkNotNull(ensureSignedIn()) { "Failed to sign in anonymously" }

        require(photo.isPublic && !photo.name.isNullOrBlank() && photo.snippets.isNotEmpty()) {
            "Only public photos with a name and snippets can be published"
        }

        val imageUrl = if (photo.uriString.startsWith("http://") || photo.uriString.startsWith("https://")) {
            photo.uriString
        } else {
            uploadImageToSupabase(uid = uid, photoId = photo.id, uriString = photo.uriString)
        }

        val showLocation = PhotoPrivacyPrefs.isLocationShownInPublicLiveShots(context, photo.id)
        val payload = hashMapOf<String, Any?>(
            FIELD_OWNER_UID to uid,
            FIELD_IMAGE_URL to imageUrl,
            FIELD_DATE to photo.date,
            FIELD_SNIPPETS to photo.snippets,
            FIELD_BOX_IDS to photo.collections,
            FIELD_WIDTH_PX to photo.widthPx,
            FIELD_HEIGHT_PX to photo.heightPx,
            FIELD_IS_PUBLIC to photo.isPublic,
            FIELD_LOCATION_NAME to if (showLocation) photo.locationName else null,
            FIELD_RATING to photo.rating,
            FIELD_NAME to photo.name
        )

        db.collection(SHOTS_COLLECTION)
            .document(photo.id)
            .set(payload, SetOptions.merge())
            .awaitResult()
    }

    override suspend fun unpublishShot(photoId: String): Result<Unit> = runCatching {
        val db = checkNotNull(firestore) { "Firebase is not configured yet" }

        db.collection(SHOTS_COLLECTION)
            .document(photoId)
            .delete()
            .awaitResult()
    }

    private suspend fun uploadImageToSupabase(
        uid: String,
        photoId: String,
        uriString: String
    ): String = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)
        val mimeType = context.contentResolver.getType(uri)?.lowercase() ?: "image/jpeg"
        val ext = when {
            mimeType.contains("png") -> "png"
            mimeType.contains("webp") -> "webp"
            else -> "jpg"
        }
        val contentType = when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val imageBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to read image bytes from $uriString")

        val objectPath = "$uid/$photoId.$ext"
        val uploadUrl = "$SUPABASE_URL/storage/v1/object/$SUPABASE_BUCKET/$objectPath"
        val connection = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
            setRequestProperty("Authorization", "Bearer $SUPABASE_PUBLISHABLE_KEY")
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("x-upsert", "true")
            setFixedLengthStreamingMode(imageBytes.size)
        }

        try {
            connection.outputStream.use { it.write(imageBytes) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val errorBody = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                error("Supabase upload failed ($code): $errorBody")
            }
            "$SUPABASE_URL/storage/v1/object/public/$SUPABASE_BUCKET/$objectPath"
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result -> cont.resume(result) }
        addOnFailureListener { exception -> cont.resumeWithException(exception) }
        addOnCanceledListener { cont.cancel() }
    }

    private companion object {
        const val TAG = "RemoteShotsRepository"
        const val SUPABASE_URL = "https://kkhhcfjfydlamemghpjn.supabase.co"
        const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_uiXX7Z6yLLWsw84VPwOLTw_4F2lFaZz"
        const val SUPABASE_BUCKET = "shots"
        const val SHOTS_COLLECTION = "shots"
        const val LIKES_SUBCOLLECTION = "likes"
        const val FIELD_OWNER_UID = "ownerUid"
        const val FIELD_IMAGE_URL = "imageUrl"
        const val FIELD_DATE = "date"
        const val FIELD_SNIPPETS = "snippets"
        const val FIELD_BOX_IDS = "boxIds"
        const val FIELD_WIDTH_PX = "widthPx"
        const val FIELD_HEIGHT_PX = "heightPx"
        const val FIELD_IS_PUBLIC = "isPublic"
        const val FIELD_LOCATION_NAME = "locationName"
        const val FIELD_RATING = "rating"
        const val FIELD_NAME = "name"
        const val FIELD_LIKES_COUNT = "likesCount"
    }
}
