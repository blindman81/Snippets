package com.android.snippets.logic

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppReleaseInfo(
    val versionName: String,
    val changelog: List<String>,
    val apkUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val htmlUrl: String?
)

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val progress: Float?,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : UpdateDownloadState
    data class Downloaded(val apkFile: File) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

data class AppUpdateState(
    val isChecking: Boolean = false,
    val hasChecked: Boolean = false,
    val currentVersion: String = "",
    val latestRelease: AppReleaseInfo? = null,
    val isUpdateAvailable: Boolean = false,
    val downloadState: UpdateDownloadState = UpdateDownloadState.Idle
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L
)

object AppUpdateManager {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/blindman81/Snippets/releases/latest"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
    private const val UPDATES_DIR = "updates"

    private val json = Json { ignoreUnknownKeys = true }
    private val checkMutex = Mutex()
    private val downloadMutex = Mutex()

    private val _state = MutableStateFlow(AppUpdateState())
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    @Volatile
    private var hasAutoLaunchedThisProcess = false

    fun consumeAutoLaunch(): Boolean {
        if (hasAutoLaunchedThisProcess) return false
        hasAutoLaunchedThisProcess = true
        return true
    }

    fun getCurrentVersionName(context: Context): String {
        return try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            packageInfo.versionName.orEmpty().ifBlank { "1.0.0" }
        } catch (_: Exception) {
            ""
        }
    }

    suspend fun checkForUpdates(context: Context): AppUpdateState = withContext(Dispatchers.IO) {
        val currentVersion = getCurrentVersionName(context.applicationContext)
        checkMutex.withLock {
            _state.update {
                it.copy(
                    isChecking = true,
                    currentVersion = currentVersion.ifBlank { it.currentVersion }
                )
            }

            try {
                val release = fetchLatestRelease()
                val updateAvailable = isNewerVersion(release.versionName, currentVersion)

                val existingApk = if (updateAvailable) {
                    findExistingApk(context.applicationContext, release)
                } else {
                    null
                }

                _state.update { previous ->
                    val nextDownloadState = when {
                        previous.downloadState is UpdateDownloadState.Downloading -> previous.downloadState
                        existingApk != null -> UpdateDownloadState.Downloaded(existingApk)
                        previous.latestRelease?.versionName == release.versionName -> previous.downloadState
                        else -> UpdateDownloadState.Idle
                    }
                    previous.copy(
                        isChecking = false,
                        hasChecked = true,
                        currentVersion = currentVersion,
                        latestRelease = release,
                        isUpdateAvailable = updateAvailable,
                        downloadState = nextDownloadState
                    )
                }
            } catch (_: Exception) {
                _state.update {
                    it.copy(
                        isChecking = false,
                        hasChecked = true,
                        currentVersion = currentVersion
                    )
                }
            }
            _state.value
        }
    }

    suspend fun downloadUpdate(context: Context, release: AppReleaseInfo) = withContext(Dispatchers.IO) {
        val apkUrl = release.apkUrl
        if (apkUrl.isNullOrBlank()) {
            _state.update {
                it.copy(downloadState = UpdateDownloadState.Error("No APK available for this release"))
            }
            return@withContext
        }

        downloadMutex.withLock {
            val currentDownload = _state.value.downloadState
            if (currentDownload is UpdateDownloadState.Downloading) return@withLock

            val appContext = context.applicationContext
            val updatesDir = File(appContext.cacheDir, UPDATES_DIR).apply { mkdirs() }
            val safeVersion = release.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val fileName = release.apkFileName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
                ?: "snippets-$safeVersion.apk"
            val targetFile = File(updatesDir, fileName)
            val tempFile = File(updatesDir, "$fileName.part")

            // Clean up stale update files
            updatesDir.listFiles()?.forEach { file ->
                if (file.name != fileName && file.name != tempFile.name) {
                    file.delete()
                }
            }

            _state.update {
                it.copy(
                    downloadState = UpdateDownloadState.Downloading(
                        progress = if (release.apkSizeBytes > 0L) 0f else null,
                        bytesDownloaded = 0L,
                        totalBytes = release.apkSizeBytes
                    )
                )
            }

            var connection: HttpURLConnection? = null
            try {
                connection = openConnectionFollowingRedirects(apkUrl, DOWNLOAD_READ_TIMEOUT_MS)
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    throw IllegalStateException("Download failed (HTTP $responseCode)")
                }

                val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
                var bytesDownloaded = 0L
                var lastReportedProgress = -1f
                var lastReportedTime = 0L

                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesDownloaded += read

                            val now = System.currentTimeMillis()
                            val progress = if (totalBytes > 0L) {
                                (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                null
                            }
                            if (now - lastReportedTime >= 80L ||
                                (progress != null && progress - lastReportedProgress >= 0.01f) ||
                                (totalBytes > 0L && bytesDownloaded >= totalBytes)
                            ) {
                                lastReportedTime = now
                                if (progress != null) lastReportedProgress = progress
                                _state.update {
                                    it.copy(
                                        downloadState = UpdateDownloadState.Downloading(
                                            progress = progress,
                                            bytesDownloaded = bytesDownloaded,
                                            totalBytes = totalBytes
                                        )
                                    )
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                _state.update {
                    it.copy(downloadState = UpdateDownloadState.Downloaded(targetFile))
                }
            } catch (e: Exception) {
                if (tempFile.exists()) tempFile.delete()
                _state.update {
                    it.copy(
                        downloadState = UpdateDownloadState.Error(
                            e.message ?: "Failed to download update"
                        )
                    )
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists()) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permissionIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permissionIntent)
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }

    private fun fetchLatestRelease(): AppReleaseInfo {
        val connection = openConnectionFollowingRedirects(
            urlString = LATEST_RELEASE_URL,
            readTimeoutMs = READ_TIMEOUT_MS,
            acceptHeader = "application/vnd.github+json"
        )
        try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("GitHub API returned HTTP $responseCode")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val dto = json.decodeFromString<GitHubReleaseDto>(body)
            val versionName = dto.tagName.trim().ifBlank { dto.name.trim() }
            val changelog = parseChangelog(dto.body)
            val apkAsset = selectApkAsset(dto.assets)

            return AppReleaseInfo(
                versionName = versionName,
                changelog = changelog,
                apkUrl = apkAsset?.browserDownloadUrl?.takeIf { it.isNotBlank() },
                apkFileName = apkAsset?.name?.takeIf { it.isNotBlank() },
                apkSizeBytes = apkAsset?.size ?: 0L,
                htmlUrl = dto.htmlUrl.takeIf { it.isNotBlank() }
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnectionFollowingRedirects(
        urlString: String,
        readTimeoutMs: Int,
        acceptHeader: String? = null
    ): HttpURLConnection {
        var currentUrl = urlString
        repeat(6) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = readTimeoutMs
                setRequestProperty("User-Agent", "Snippets-Android-Updater")
                if (acceptHeader != null) {
                    setRequestProperty("Accept", acceptHeader)
                }
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return connection
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun selectApkAsset(assets: List<GitHubAssetDto>): GitHubAssetDto? {
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apkAssets.isEmpty()) return null

        for (abi in Build.SUPPORTED_ABIS) {
            val matched = apkAssets.firstOrNull { it.name.contains(abi, ignoreCase = true) }
            if (matched != null) return matched
        }
        return apkAssets.firstOrNull()
    }

    private fun findExistingApk(context: Context, release: AppReleaseInfo): File? {
        val updatesDir = File(context.cacheDir, UPDATES_DIR)
        if (!updatesDir.exists()) return null
        val safeVersion = release.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val fileName = release.apkFileName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
            ?: "snippets-$safeVersion.apk"
        val file = File(updatesDir, fileName)
        return file.takeIf {
            it.exists() && it.length() > 0L &&
                (release.apkSizeBytes <= 0L || it.length() == release.apkSizeBytes)
        }
    }

    internal fun parseChangelog(body: String): List<String> {
        val ignoredHeadings = setOf("fixed", "new", "rework", "reworks", "removed")
        return body
            .lineSequence()
            .map { line ->
                line.trim()
                    .replace(Regex("^#+\\s*"), "")
                    .removePrefix("- ")
                    .removePrefix("* ")
                    .removePrefix("• ")
                    .replace("**", "")
                    .trim()
            }
            .filter { it.isNotBlank() && it.lowercase() !in ignoredHeadings }
            .toList()
    }

    internal fun isNewerVersion(latest: String, current: String): Boolean {
        val latestParts = normalizeVersionParts(latest)
        val currentParts = normalizeVersionParts(current)
        if (latestParts.isEmpty() || currentParts.isEmpty()) return false

        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    private fun normalizeVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return cleaned.split(".")
            .mapNotNull { it.trim().toIntOrNull() }
    }
}
