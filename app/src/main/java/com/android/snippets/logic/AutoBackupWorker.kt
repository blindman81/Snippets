package com.android.snippets.logic

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.android.snippets.data.SnippetsDatabase
import com.android.snippets.data.backup.SnippetsBackupManager
import com.android.snippets.data.preferences.UserPreferencesRepository
import com.android.snippets.data.toPhoto
import com.android.snippets.model.Photo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import java.io.File
import java.io.IOException
import java.util.Calendar
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    companion object {
        const val TAG = "AutoBackupWorker"
        const val UNIQUE_WORK_NAME = "auto_backup_work"
        const val WORK_TAG_9PM = "auto_backup_9pm"
        const val BACKUP_FOLDER_NAME = "SnippetsBackups"
        const val BACKUP_FILE_NAME = "SnippetsAutoBackup.zip"
        private const val TEMP_BACKUP_FILE_NAME = "SnippetsAutoBackup.zip.tmp"
        private val BACKUP_FILE_STEM = BACKUP_FILE_NAME.removeSuffix(".zip")
        private val DUPLICATE_BACKUP_NAME_REGEX = Regex("""^${Regex.escape(BACKUP_FILE_STEM)} \(\d+\)\.zip$""")
        const val SCHEDULE_DISABLED = "Disabled"
        const val SCHEDULE_9PM = "Daily at 9:00 PM"
        const val BACKUP_HOUR = 21
        const val BACKUP_MINUTE = 0
        private val RESCHEDULE_MIN_LEAD_MS = TimeUnit.MINUTES.toMillis(15)

        fun isScheduleEnabled(schedule: String): Boolean = schedule != SCHEDULE_DISABLED

        fun normalizeSchedule(schedule: String): String =
            if (isScheduleEnabled(schedule)) SCHEDULE_9PM else SCHEDULE_DISABLED

        /** Returns the legacy public Downloads folder used on Android versions before MediaStore Downloads. */
        @Suppress("DEPRECATION")
        fun getBackupDirectory(): File {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            return File(downloadsDir, BACKUP_FOLDER_NAME).apply {
                if (!exists()) mkdirs()
            }
        }

        /**
         * Computes the delay in milliseconds until the next 9:00 PM occurrence.
         * Passing a positive [minLeadMillis] ensures rescheduling from inside a 9 PM run
         * advances to tomorrow's 9:00 PM rather than re-triggering on the same evening.
         */
        fun calculateNextBackupDelayMillis(
            nowMillis: Long = System.currentTimeMillis(),
            minLeadMillis: Long = 0L
        ): Long {
            val threshold = nowMillis + minLeadMillis
            val target = Calendar.getInstance().apply {
                timeInMillis = threshold
                set(Calendar.HOUR_OF_DAY, BACKUP_HOUR)
                set(Calendar.MINUTE, BACKUP_MINUTE)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (target.timeInMillis <= threshold) {
                target.add(Calendar.DAY_OF_YEAR, 1)
            }
            return (target.timeInMillis - nowMillis).coerceAtLeast(0L)
        }

        fun schedule(context: Context, schedule: String, replaceExisting: Boolean = true) {
            val workManager = WorkManager.getInstance(context.applicationContext)
            if (!isScheduleEnabled(schedule)) {
                workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
                return
            }

            val policy = if (replaceExisting) {
                ExistingWorkPolicy.REPLACE
            } else {
                ExistingWorkPolicy.KEEP
            }
            enqueueNextBackup(
                workManager = workManager,
                delayMillis = calculateNextBackupDelayMillis(),
                policy = policy
            )
        }

        suspend fun reconcileSchedule(context: Context) {
            val appContext = context.applicationContext
            val repo = UserPreferencesRepository.getInstance(appContext)
            val storedSchedule = repo.autoBackupScheduleFlow.first()
            if (!isScheduleEnabled(storedSchedule)) {
                schedule(appContext, SCHEDULE_DISABLED)
                return
            }

            val needsMigration = storedSchedule != SCHEDULE_9PM
            if (needsMigration) {
                repo.updateAutoBackupSchedule(SCHEDULE_9PM)
            }

            val workManager = WorkManager.getInstance(appContext)
            val existingInfos = runCatching {
                workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_WORK_NAME).first()
            }.getOrDefault(emptyList())
            val hasActiveSchedule = existingInfos.any { info ->
                !info.state.isFinished && WORK_TAG_9PM in info.tags
            }

            schedule(
                context = appContext,
                schedule = SCHEDULE_9PM,
                replaceExisting = needsMigration || !hasActiveSchedule
            )
        }

        private fun enqueueNextBackup(
            workManager: WorkManager,
            delayMillis: Long,
            policy: ExistingWorkPolicy
        ) {
            val workRequest = OneTimeWorkRequestBuilder<AutoBackupWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiresBatteryNotLow(true)
                        .setRequiresStorageNotLow(true)
                        .build()
                )
                .addTag(WORK_TAG_9PM)
                .build()

            workManager.enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                policy,
                workRequest
            )
        }

        private val json = Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }

        private val VOLATILE_KEYS = setOf("exportedAt", "surfacedTime", "lastViewedTime", "isViewed")

        fun sanitizeForComparison(element: JsonElement): JsonElement {
            return when (element) {
                is JsonObject -> {
                    buildJsonObject {
                        for ((key, value) in element) {
                            if (key !in VOLATILE_KEYS) {
                                put(key, sanitizeForComparison(value))
                            }
                        }
                    }
                }
                is JsonArray -> {
                    JsonArray(element.map { sanitizeForComparison(it) })
                }
                else -> element
            }
        }

        fun hasNewChanges(existing: JsonObject, current: JsonObject): Boolean {
            val sanitizedExisting = sanitizeForComparison(existing) as JsonObject
            val sanitizedCurrent = sanitizeForComparison(current) as JsonObject
            val allKeys = sanitizedExisting.keys + sanitizedCurrent.keys
            for (key in allKeys) {
                val existingElem = sanitizedExisting[key]
                val currentElem = sanitizedCurrent[key]
                if (existingElem != currentElem) {
                    return true
                }
            }
            return false
        }

        fun readBackupJson(file: File): String? {
            return try {
                if (file.name.endsWith(".zip", ignoreCase = true)) {
                    ZipFile(file).use { zipFile ->
                        val entry = zipFile.getEntry("backup.json")
                            ?: zipFile.entries().asSequence().firstOrNull { it.name.endsWith(".json", ignoreCase = true) }
                        entry?.let {
                            zipFile.getInputStream(it).bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() }
                        }
                    }
                } else {
                    file.readText()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error reading backup JSON from ${file.name}", e)
                null
            }
        }

        private fun isAutoBackupDisplayName(displayName: String?): Boolean =
            displayName == BACKUP_FILE_NAME || (displayName != null && DUPLICATE_BACKUP_NAME_REGEX.matches(displayName))

        private fun findPublishedBackups(context: Context): List<Uri> {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$BACKUP_FOLDER_NAME/"
            val projection = arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME)
            val selection = "${MediaStore.Downloads.RELATIVE_PATH} = ? AND ${MediaStore.Downloads.DISPLAY_NAME} LIKE ?"
            val args = arrayOf(relativePath, "$BACKUP_FILE_STEM%.zip")
            return context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                "${MediaStore.Downloads.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                buildList {
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                    val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                    while (cursor.moveToNext()) {
                        val displayName = cursor.getString(nameColumn)
                        if (isAutoBackupDisplayName(displayName)) {
                            add(
                                ContentUris.withAppendedId(
                                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                    cursor.getLong(idColumn)
                                )
                            )
                        }
                    }
                }
            }.orEmpty()
        }

        private fun findPublishedBackup(context: Context): Uri? = findPublishedBackups(context).firstOrNull()

        private fun readBackupJson(context: Context, uri: Uri): String? {
            return try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    ZipInputStream(input.buffered()).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory && entry.name.endsWith(".json", ignoreCase = true)) {
                                return zip.bufferedReader(Charsets.UTF_8).use { it.readText() }
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                        null
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error reading published backup", e)
                null
            }
        }

        private fun publishBackup(context: Context, tempFile: File, legacyBackupFile: File) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                if (legacyBackupFile.exists()) legacyBackupFile.delete()
                if (!tempFile.renameTo(legacyBackupFile)) {
                    tempFile.copyTo(legacyBackupFile, overwrite = true)
                    tempFile.delete()
                }
                return
            }

            val resolver = context.contentResolver
            val previousBackups = findPublishedBackups(context)
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$BACKUP_FOLDER_NAME/"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, "$BACKUP_FILE_NAME.tmp")
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val temporaryUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Unable to create backup in Downloads")
            try {
                resolver.openOutputStream(temporaryUri, "w")?.use { output ->
                    tempFile.inputStream().buffered().use { it.copyTo(output) }
                } ?: throw IOException("Unable to write backup in Downloads")

                // Delete previous backups before publishing so MediaStore does not auto-rename to " (1)", " (2)", etc.
                previousBackups.forEach { previousUri ->
                    if (previousUri != temporaryUri) {
                        runCatching { resolver.delete(previousUri, null, null) }
                    }
                }

                val published = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, BACKUP_FILE_NAME)
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                if (resolver.update(temporaryUri, published, null, null) == 0) {
                    throw IOException("Unable to publish backup in Downloads")
                }
            } catch (e: Exception) {
                resolver.delete(temporaryUri, null, null)
                throw e
            } finally {
                tempFile.delete()
            }
        }

        fun getReferenceBackupFile(backupDir: File): File? {
            val backupFile = File(backupDir, BACKUP_FILE_NAME)
            if (backupFile.exists()) return backupFile

            val previousBackupFile = File(backupDir, "SnippetsBackup.zip")
            if (previousBackupFile.exists()) return previousBackupFile

            val otherFiles = backupDir.listFiles { _, name ->
                name.startsWith("snippets_backup_auto_") && (name.endsWith(".zip") || name.endsWith(".json"))
            } ?: return null
            return otherFiles.filter { it.isFile }.maxByOrNull { it.lastModified() }
        }

        data class BackupData(
            val jsonObject: JsonObject,
            val photos: List<Photo>,
            val collections: List<String>,
            val collectionIcons: Map<String, String>,
            val snippetFirstSeenTimes: Map<String, Long>
        )

        suspend fun buildBackupData(context: Context): BackupData {
            val appContext = context.applicationContext
            val db = SnippetsDatabase.getInstance(appContext)
            val roomPhotos = try {
                db.photoDao().getAllPhotosSync().map { it.toPhoto() }
            } catch (_: Exception) {
                emptyList()
            }
            val roomCollections = try {
                db.collectionDao().getAllCollectionsSync()
            } catch (_: Exception) {
                emptyList()
            }

            val collectionNames = roomCollections.map { it.name }
            val collectionIcons = roomCollections.mapNotNull { it.icon?.let { icon -> it.name to icon } }.toMap()

            val prefsRepo = UserPreferencesRepository.getInstance(appContext)
            val prefs = prefsRepo.userPreferencesFlow.first()
            val snippetFirstSeenTimes: Map<String, Long> = try {
                json.decodeFromString(prefs.snippetFirstSeenJson)
            } catch (_: Exception) {
                emptyMap()
            }

            val jsonObject = SnippetsBackupManager(db, prefsRepo).generateBackupJsonObject(
                photos = roomPhotos,
                userCollections = collectionNames,
                collectionIcons = collectionIcons,
                snippetFirstSeenTimes = snippetFirstSeenTimes,
                context = appContext
            )

            return BackupData(
                jsonObject = jsonObject,
                photos = roomPhotos,
                collections = collectionNames,
                collectionIcons = collectionIcons,
                snippetFirstSeenTimes = snippetFirstSeenTimes
            )
        }
    }

    override suspend fun doWork(): Result {
        val repo = UserPreferencesRepository.getInstance(applicationContext)
        val schedule = repo.userPreferencesFlow.first().autoBackupSchedule
        Log.d(TAG, "AutoBackupWorker triggered. Schedule: $schedule")

        if (!isScheduleEnabled(schedule)) {
            WorkManager.getInstance(applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
            return Result.success()
        }

        if (schedule != SCHEDULE_9PM) {
            repo.updateAutoBackupSchedule(SCHEDULE_9PM)
        }

        return try {
            val performed = withTimeoutOrNull(10 * 60 * 1000L) {
                performBackup()
            }
            if (performed == null) {
                Log.w(TAG, "Auto backup timed out.")
                return if (runAttemptCount >= 3) {
                    // Use APPEND_OR_REPLACE + Result.success() so the chained next-day run is not marked FAILED or cancelled.
                    scheduleNextFromWorker(minLeadMillis = RESCHEDULE_MIN_LEAD_MS, policy = ExistingWorkPolicy.APPEND_OR_REPLACE)
                    Result.success()
                } else {
                    Result.retry()
                }
            }
            if (performed) {
                Log.d(TAG, "Auto backup completed successfully.")
            } else {
                Log.d(TAG, "Auto backup skipped: no new changes.")
            }
            scheduleNextFromWorker(minLeadMillis = RESCHEDULE_MIN_LEAD_MS, policy = ExistingWorkPolicy.APPEND_OR_REPLACE)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Auto backup failed", e)
            if (runAttemptCount >= 3) {
                scheduleNextFromWorker(minLeadMillis = RESCHEDULE_MIN_LEAD_MS, policy = ExistingWorkPolicy.APPEND_OR_REPLACE)
                Result.success()
            } else {
                Result.retry()
            }
        }
    }

    private fun scheduleNextFromWorker(minLeadMillis: Long, policy: ExistingWorkPolicy) {
        enqueueNextBackup(
            workManager = WorkManager.getInstance(applicationContext),
            delayMillis = calculateNextBackupDelayMillis(minLeadMillis = minLeadMillis),
            policy = policy
        )
    }

    private suspend fun performBackup(): Boolean {
        val backupDir = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) getBackupDirectory() else applicationContext.cacheDir
        val backupZipFile = File(backupDir, BACKUP_FILE_NAME)
        val backupData = buildBackupData(applicationContext)

        val referenceUri = findPublishedBackup(applicationContext)
        val referenceFile = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) getReferenceBackupFile(backupDir) else null
        if (referenceUri != null || (referenceFile != null && referenceFile.exists())) {
            val referenceName = referenceUri?.let { BACKUP_FILE_NAME } ?: referenceFile?.name ?: "published backup"
            try {
                val existingJsonString = referenceUri?.let { readBackupJson(applicationContext, it) }
                    ?: referenceFile?.let { readBackupJson(it) }
                if (existingJsonString != null) {
                    val existingJson: JsonObject = json.decodeFromString(existingJsonString)
                    if (!hasNewChanges(existingJson, backupData.jsonObject)) {
                        Log.d(TAG, "No new changes detected compared to $referenceName. Skipping auto backup.")
                        return false
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to read or parse existing backup file $referenceName, continuing with backup", e)
            }
        }

        Log.d(TAG, "New changes detected or no existing backup. Creating auto backup file: ${backupZipFile.absolutePath}")
        val tempFile = File(backupDir, TEMP_BACKUP_FILE_NAME)

        return try {
            val db = SnippetsDatabase.getInstance(applicationContext)
            val prefsRepo = UserPreferencesRepository.getInstance(applicationContext)
            val backupManager = SnippetsBackupManager(db, prefsRepo)

            backupManager.exportBackup(
                context = applicationContext,
                file = tempFile,
                photos = backupData.photos,
                userCollections = backupData.collections,
                collectionIcons = backupData.collectionIcons,
                snippetFirstSeenTimes = backupData.snippetFirstSeenTimes
            )

            if (!tempFile.exists()) throw IOException("Backup archive was not created")
            publishBackup(applicationContext, tempFile, backupZipFile)

            Log.d(TAG, "Auto backup completed successfully.")
            true
        } catch (e: Exception) {
            if (tempFile.exists()) {
                tempFile.delete()
            }
            throw e
        }
    }

}
