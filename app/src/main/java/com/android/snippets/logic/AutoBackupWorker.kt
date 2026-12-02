package com.android.snippets.logic

import android.content.Context
import com.android.snippets.model.ThemePreference
import android.os.Environment
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.android.snippets.data.backup.SnippetsBackupManager
import com.android.snippets.data.toPhoto
import com.android.snippets.data.preferences.UserPreferencesRepository
import com.android.snippets.model.Photo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.util.Calendar
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    companion object {
        const val TAG = "AutoBackupWorker"
        const val UNIQUE_WORK_NAME = "auto_backup_work"
        const val SCHEDULE_DISABLED = "Disabled"
        const val SCHEDULE_9PM = "Daily at 9:00 PM"
        const val BACKUP_HOUR = 21
        const val BACKUP_MINUTE = 0
        private const val BACKUP_FILE_SUFFIX = "daily"
        private val RESCHEDULE_MIN_LEAD_MS = TimeUnit.MINUTES.toMillis(5)

        fun isScheduleEnabled(schedule: String): Boolean = schedule != SCHEDULE_DISABLED

        fun normalizeSchedule(schedule: String): String =
            if (isScheduleEnabled(schedule)) SCHEDULE_9PM else SCHEDULE_DISABLED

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

        fun isWithinBackupWindow(nowMillis: Long = System.currentTimeMillis()): Boolean {
            val calendar = Calendar.getInstance().apply { timeInMillis = nowMillis }
            return calendar.get(Calendar.HOUR_OF_DAY) == BACKUP_HOUR
        }

        fun schedule(context: Context, schedule: String, replaceExisting: Boolean = true) {
            val workManager = WorkManager.getInstance(context)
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
            val repo = UserPreferencesRepository.getInstance(context.applicationContext)
            val storedSchedule = repo.autoBackupScheduleFlow.first()
            if (!isScheduleEnabled(storedSchedule)) {
                schedule(context, SCHEDULE_DISABLED)
                return
            }

            val needsMigration = storedSchedule != SCHEDULE_9PM
            if (needsMigration) {
                repo.updateAutoBackupSchedule(SCHEDULE_9PM)
            }
            schedule(context, SCHEDULE_9PM, replaceExisting = needsMigration)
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

        fun getReferenceBackupFile(backupDir: File, suffix: String): File? {
            val backupFile = File(backupDir, "snippets_backup_auto_$suffix.zip")
            if (backupFile.exists()) return backupFile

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
            val db = com.android.snippets.data.SnippetsDatabase.getInstance(context)
            val roomPhotos = try {
                db.photoDao().getAllPhotosSync().map { it.toPhoto() }
            } catch (e: Exception) {
                emptyList()
            }
            val roomCollections = try {
                db.collectionDao().getAllCollectionsSync()
            } catch (e: Exception) {
                emptyList()
            }

            val collectionNames = roomCollections.map { it.name }
            val collectionIcons = roomCollections.mapNotNull { it.icon?.let { icon -> it.name to icon } }.toMap()

            val prefs = UserPreferencesRepository(context).userPreferencesFlow.first()
            val snippetFirstSeenTimes: Map<String, Long> = try {
                json.decodeFromString(prefs.snippetFirstSeenJson)
            } catch (_: Exception) {
                emptyMap()
            }

            val jsonObject = buildJsonObject {
                put("version", 2)
                put("photos", json.encodeToJsonElement(roomPhotos))
                put("collections", json.encodeToJsonElement(collectionNames))
                put("collectionIcons", json.encodeToJsonElement(collectionIcons))
                put("snippetFirstSeenTimes", json.encodeToJsonElement(snippetFirstSeenTimes))

                putJsonObject("settings") {
                    put("theme_preference", prefs.themePreference)
                    put("use_dynamic_colors", prefs.useDynamicColors)
                    put("expand_label_icon", prefs.expandLabelIcon)
                    put("expand_calendar_icon", prefs.expandCalendarIcon)
                    put("expand_location_icon", prefs.expandLocationIcon)
                    put("show_snippet_photo_count", prefs.showSnippetPhotoCount)
                    put("cookie_orientation_tilt", prefs.cookieOrientationTilt)
                    put("reduce_blur_effects", prefs.reduceBlurEffects)
                    put("show_add_snippet_button", prefs.showAddSnippetButton)
                    put("auto_backup_schedule", prefs.autoBackupSchedule)
                    put("notification_reminder_enabled", prefs.notificationReminderEnabled)
                    put("notification_reminder_hour", prefs.notificationReminderHour)
                    put("notification_reminder_minute", prefs.notificationReminderMinute)
                    put("snippet_sort_type", prefs.snippetSortType)
                    put("is_sort_ascending", prefs.isSortAscending)
                    put("selected_filter_snippets", json.encodeToJsonElement(prefs.selectedFilterSnippets.sorted()))
                    put("display_mode", prefs.displayMode)
                    put("collection_display_modes_json", prefs.collectionDisplayModesJson)
                    put("photo_sort_type", prefs.photoSortType)
                    put("collection_photo_sort_types_json", prefs.collectionPhotoSortTypesJson)
                    put("last_seen_yearly_recap_year", prefs.lastSeenYearlyRecapYear)
                    put("last_seen_monthly_recap_period", prefs.lastSeenMonthlyRecapPeriod)
                }
            }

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

        if (!isWithinBackupWindow()) {
            Log.d(TAG, "Outside 9:00 PM backup window. Rescheduling for next 9:00 PM.")
            scheduleNextFromWorker(minLeadMillis = 0L, policy = ExistingWorkPolicy.APPEND_OR_REPLACE)
            return Result.success()
        }

        return try {
            val performed = withTimeoutOrNull(10 * 60 * 1000L) {
                performBackup(BACKUP_FILE_SUFFIX)
            }
            if (performed == null) {
                Log.w(TAG, "Auto backup timed out.")
                return if (runAttemptCount >= 3) {
                    scheduleNextFromWorker(minLeadMillis = RESCHEDULE_MIN_LEAD_MS, policy = ExistingWorkPolicy.REPLACE)
                    Result.failure()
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
                scheduleNextFromWorker(minLeadMillis = RESCHEDULE_MIN_LEAD_MS, policy = ExistingWorkPolicy.REPLACE)
                Result.failure()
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

    private suspend fun performBackup(suffix: String): Boolean {
        val backupDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "SnippetsBackups")
        if (!backupDir.exists()) backupDir.mkdirs()

        val backupZipFile = File(backupDir, "snippets_backup_auto_$suffix.zip")
        val backupData = buildBackupData(applicationContext)

        val referenceFile = getReferenceBackupFile(backupDir, suffix)
        if (backupZipFile.exists() && referenceFile != null && referenceFile.exists()) {
            try {
                val existingJsonString = readBackupJson(referenceFile)
                if (existingJsonString != null) {
                    val existingJson: JsonObject = json.decodeFromString(existingJsonString)
                    if (!hasNewChanges(existingJson, backupData.jsonObject)) {
                        Log.d(TAG, "No new changes detected compared to ${referenceFile.name}. Skipping auto backup.")
                        return false
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to read or parse existing backup file ${referenceFile.name}, continuing with backup", e)
            }
        }

        Log.d(TAG, "New changes detected or no existing backup. Creating auto backup file: ${backupZipFile.absolutePath}")
        val tempFile = File(backupDir, "snippets_backup_auto_$suffix.zip.tmp")

        return try {
            val db = com.android.snippets.data.SnippetsDatabase.getInstance(applicationContext)
            val prefsRepo = UserPreferencesRepository(applicationContext)
            val backupManager = SnippetsBackupManager(db, prefsRepo)

            backupManager.exportBackup(
                context = applicationContext,
                file = tempFile,
                photos = backupData.photos,
                userCollections = backupData.collections,
                collectionIcons = backupData.collectionIcons,
                snippetFirstSeenTimes = backupData.snippetFirstSeenTimes
            )

            if (tempFile.exists()) {
                if (backupZipFile.exists()) {
                    backupZipFile.delete()
                }
                if (!tempFile.renameTo(backupZipFile)) {
                    tempFile.copyTo(backupZipFile, overwrite = true)
                    tempFile.delete()
                }
            }

            // Clean up obsolete legacy .json auto backup file if present
            val legacyJsonFile = File(backupDir, "snippets_backup_auto_$suffix.json")
            if (legacyJsonFile.exists()) {
                legacyJsonFile.delete()
            }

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
