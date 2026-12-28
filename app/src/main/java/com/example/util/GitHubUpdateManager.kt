package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Date
import java.util.Locale

data class GitHubReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val contentType: String,
    val sha256Digest: String? = null
) {
    val isApk: Boolean
        get() = name.endsWith(".apk", ignoreCase = true) ||
            contentType.equals("application/vnd.android.package-archive", ignoreCase = true)

    val formattedSize: String
        get() = when {
            sizeBytes <= 0L -> "App package"
            sizeBytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
            sizeBytes >= 1024L -> String.format(Locale.US, "%.0f KB", sizeBytes / 1024.0)
            else -> "$sizeBytes B"
        }
}

data class GitHubReleaseInfo(
    val tagName: String,
    val cleanVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val publishedAt: String,
    val htmlUrl: String,
    val isPrerelease: Boolean,
    val apkAsset: GitHubReleaseAsset?,
    val checksumAssetUrl: String? = null,
    val allAssets: List<GitHubReleaseAsset> = emptyList()
)

sealed interface AppUpdateCheckState {
    data object Idle : AppUpdateCheckState
    data object Checking : AppUpdateCheckState
    data class UpToDate(
        val currentVersion: String,
        val latestRelease: GitHubReleaseInfo?,
        val checkedAtLabel: String
    ) : AppUpdateCheckState
    data class UpdateAvailable(
        val currentVersion: String,
        val latestRelease: GitHubReleaseInfo,
        val checkedAtLabel: String
    ) : AppUpdateCheckState
    data class NoReleasesPublished(
        val currentVersion: String,
        val checkedAtLabel: String
    ) : AppUpdateCheckState
    data class Error(
        val currentVersion: String,
        val message: String
    ) : AppUpdateCheckState
}

sealed interface AppUpdateDownloadState {
    data object Idle : AppUpdateDownloadState
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progressFraction: Float?
    ) : AppUpdateDownloadState
    data object Verifying : AppUpdateDownloadState
    data class ReadyToInstall(
        val apkFile: File,
        val fileName: String
    ) : AppUpdateDownloadState
    data class NeedsInstallPermission(
        val apkFile: File,
        val fileName: String
    ) : AppUpdateDownloadState
    data class InstallerLaunched(
        val apkFile: File,
        val fileName: String
    ) : AppUpdateDownloadState
    data class Failed(
        val message: String
    ) : AppUpdateDownloadState
}

object GitHubUpdateManager {

    private const val PREFS_NAME = "kiranaflow_updater_prefs"
    private const val KEY_AUTO_CHECK_STARTUP = "auto_check_on_startup"
    private const val KEY_INCLUDE_PRERELEASES = "include_prereleases"
    private const val KEY_LAST_CHECK_TIME = "last_check_time_label"
    private const val UPDATES_SUBDIR = "updates"
    private const val MIN_VALID_APK_BYTES = 64L * 1024L
    private const val MAX_REDIRECTS = 10

    fun currentInstalledVersion(): String = BuildConfig.VERSION_NAME

    fun currentInstalledVersionCode(): Int = BuildConfig.VERSION_CODE

    internal fun configuredRepoSlug(): String = normalizeRepoSlug(BuildConfig.UPDATE_REPO_SLUG)

    fun isAutoCheckEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_CHECK_STARTUP, true)

    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_CHECK_STARTUP, enabled)
            .apply()
    }

    fun isIncludePrereleases(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_INCLUDE_PRERELEASES, false)

    fun setIncludePrereleases(context: Context, include: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_INCLUDE_PRERELEASES, include)
            .apply()
    }

    fun getLastCheckedLabel(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_CHECK_TIME, "Never checked") ?: "Never checked"

    private fun saveLastCheckedLabel(context: Context, label: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_CHECK_TIME, label)
            .apply()
    }

    fun normalizeRepoSlug(rawInput: String): String {
        val trimmed = rawInput.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix("/")
            .removeSuffix("/releases")
            .removeSuffix("/releases/latest")
            .removeSuffix(".git")
            .trim()
        val parts = trimmed.split("/").filter { it.isNotBlank() }
        return if (parts.size >= 2) {
            "${parts[0]}/${parts[1]}"
        } else {
            trimmed
        }
    }

    fun isValidRepoSlug(slug: String): Boolean {
        val clean = normalizeRepoSlug(slug)
        val regex = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
        return regex.matches(clean)
    }

    /**
     * Compares semantic versions/tags such as "v1.2.0", "1.2.0-beta.1", "v2.0".
     * Returns positive if remoteTag > localVersion, 0 if equal, negative if remoteTag < localVersion.
     */
    fun compareVersions(remoteTag: String, localVersion: String): Int {
        val remoteParts = extractNumericVersionParts(remoteTag)
        val localParts = extractNumericVersionParts(localVersion)
        val maxLen = maxOf(remoteParts.size, localParts.size, 3)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        val remotePre = extractPrereleaseLabel(remoteTag)
        val localPre = extractPrereleaseLabel(localVersion)
        return comparePrereleaseLabels(remotePre, localPre)
    }

    fun extractNumericVersionParts(versionOrTag: String): List<Int> {
        val cleaned = versionOrTag.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        return cleaned.split(".")
            .mapNotNull { segment ->
                segment.filter { it.isDigit() }.toIntOrNull()
            }
            .ifEmpty { listOf(0) }
    }

    private fun extractPrereleaseLabel(versionOrTag: String): String? {
        val withoutBuild = versionOrTag.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("+")
        val dashIndex = withoutBuild.indexOf('-')
        if (dashIndex < 0 || dashIndex >= withoutBuild.lastIndex) return null
        return withoutBuild.substring(dashIndex + 1).trim().takeIf { it.isNotEmpty() }
    }

    private fun comparePrereleaseLabels(remotePre: String?, localPre: String?): Int {
        if (remotePre == null && localPre == null) return 0
        if (remotePre == null) return 1
        if (localPre == null) return -1

        val rTokens = remotePre.split('.', '-', '_')
        val lTokens = localPre.split('.', '-', '_')
        val maxTokens = maxOf(rTokens.size, lTokens.size)
        for (i in 0 until maxTokens) {
            val rTok = rTokens.getOrNull(i) ?: return -1
            val lTok = lTokens.getOrNull(i) ?: return 1
            val rNum = rTok.toIntOrNull()
            val lNum = lTok.toIntOrNull()
            val cmp = when {
                rNum != null && lNum != null -> rNum.compareTo(lNum)
                rNum != null -> -1
                lNum != null -> 1
                else -> rTok.lowercase(Locale.ROOT).compareTo(lTok.lowercase(Locale.ROOT))
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    fun parseSha256Hex(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val cleaned = rawText.trim().removePrefix("sha256:").trim()
        val match = Regex("\\b([A-Fa-f0-9]{64})\\b").find(cleaned) ?: return null
        return match.groupValues[1].lowercase(Locale.ROOT)
    }

    fun formatReleaseNotesForDisplay(rawNotes: String): String {
        val cleanedLines = rawNotes
            .replace("\r\n", "\n")
            .lineSequence()
            .map { it.trim() }
            .filterNot { line ->
                val lower = line.lowercase(Locale.ROOT)
                lower.startsWith("**full changelog**") ||
                    lower.startsWith("full changelog:") ||
                    lower.contains("/compare/") ||
                    Regex("^https?://\\S+$").matches(line)
            }
            .map { line ->
                var clean = line
                if (clean.startsWith("### ")) clean = clean.removePrefix("### ").trim()
                else if (clean.startsWith("## ")) clean = clean.removePrefix("## ").trim()
                else if (clean.startsWith("# ")) clean = clean.removePrefix("# ").trim()
                if (clean.startsWith("- ") || clean.startsWith("* ")) {
                    clean = "• " + clean.substring(2).trim()
                }
                clean = clean
                    .replace("**", "")
                    .replace("`", "")
                    .replace(Regex("https?://\\S+"), "")
                    .trim()
                clean
            }
            .toList()

        val collapsed = buildString {
            var lastWasBlank = true
            for (line in cleanedLines) {
                if (line.isBlank()) {
                    if (!lastWasBlank) {
                        append('\n')
                        lastWasBlank = true
                    }
                } else {
                    if (isNotEmpty() && lastWasBlank && last() != '\n') append('\n')
                    append(line)
                    append('\n')
                    lastWasBlank = false
                }
            }
        }.trim()

        return collapsed.ifBlank {
            "Performance improvements, smoother billing flows, and stability updates."
        }
    }

    fun parseReleaseJson(jsonString: String): GitHubReleaseInfo {
        val obj = JSONObject(jsonString)
        return parseReleaseObject(obj)
    }

    private fun parseReleaseObject(obj: JSONObject): GitHubReleaseInfo {
        val rawTag = obj.optString("tag_name", "").ifBlank { obj.optString("name", "v1.0.0") }
        val cleanVer = rawTag.removePrefix("v").removePrefix("V").ifBlank { rawTag }
        val title = obj.optString("name", "").ifBlank { "KiranaFlow $rawTag" }
        val body = obj.optString("body", "").ifBlank {
            "Performance improvements, smoother billing flows, and stability updates."
        }
        val htmlUrl = obj.optString("html_url", "")
        val publishedRaw = obj.optString("published_at", "")
        val publishedFormatted = publishedRaw.substringBefore("T").ifBlank { "Recent release" }
        val isPrerelease = obj.optBoolean("prerelease", false)

        val assetsArray = obj.optJSONArray("assets") ?: JSONArray()
        val parsedAssets = mutableListOf<GitHubReleaseAsset>()
        var checksumUrl: String? = null

        for (i in 0 until assetsArray.length()) {
            val assetObj = assetsArray.optJSONObject(i) ?: continue
            val name = assetObj.optString("name", "")
            val downloadUrl = assetObj.optString("browser_download_url", "")
            val size = assetObj.optLong("size", 0L)
            val contentType = assetObj.optString("content_type", "")
            val digest = parseSha256Hex(assetObj.optString("digest", ""))
            if (name.isNotBlank() && downloadUrl.isNotBlank()) {
                if (name.endsWith(".sha256", ignoreCase = true) ||
                    name.equals("sha256sums.txt", ignoreCase = true)
                ) {
                    checksumUrl = downloadUrl
                }
                parsedAssets.add(
                    GitHubReleaseAsset(
                        name = name,
                        downloadUrl = downloadUrl,
                        sizeBytes = size,
                        contentType = contentType,
                        sha256Digest = digest
                    )
                )
            }
        }

        val apkAsset = parsedAssets.firstOrNull { it.isApk }
        val preferredChecksumUrl = parsedAssets.firstOrNull {
            apkAsset != null && it.name.equals("${apkAsset.name}.sha256", ignoreCase = true)
        }?.downloadUrl ?: checksumUrl

        return GitHubReleaseInfo(
            tagName = rawTag,
            cleanVersion = cleanVer,
            releaseTitle = title,
            releaseNotes = body,
            publishedAt = publishedFormatted,
            htmlUrl = htmlUrl,
            isPrerelease = isPrerelease,
            apkAsset = apkAsset,
            checksumAssetUrl = preferredChecksumUrl,
            allAssets = parsedAssets
        )
    }

    suspend fun checkForUpdates(
        context: Context,
        includePrereleasesOverride: Boolean? = null,
        repoSlugOverride: String? = null
    ): AppUpdateCheckState = withContext(Dispatchers.IO) {
        val currentVer = currentInstalledVersion()
        val repoSlug = normalizeRepoSlug(repoSlugOverride ?: configuredRepoSlug())
        val includePrereleases = includePrereleasesOverride ?: isIncludePrereleases(context)

        if (repoSlug.isBlank() || !isValidRepoSlug(repoSlug)) {
            return@withContext AppUpdateCheckState.Error(
                currentVersion = currentVer,
                message = "Update configuration is unavailable in this build."
            )
        }

        val endpoint = if (includePrereleases) {
            "https://api.github.com/repos/$repoSlug/releases?per_page=10"
        } else {
            "https://api.github.com/repos/$repoSlug/releases/latest"
        }

        return@withContext try {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "KiranaFlow-Android-Updater/$currentVer")
            }

            try {
                val code = conn.responseCode
                val nowLabel = BarcodeAndReceiptUtils.formatDateTime(Date())
                saveLastCheckedLabel(context, nowLabel)

                when (code) {
                    200 -> {
                        val bodyStr = conn.inputStream.bufferedReader().use { it.readText() }
                        val releaseInfo = if (includePrereleases) {
                            val arr = JSONArray(bodyStr)
                            var chosen: GitHubReleaseInfo? = null
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                if (obj.optBoolean("draft", false)) continue
                                chosen = parseReleaseObject(obj)
                                break
                            }
                            if (chosen == null) {
                                return@withContext AppUpdateCheckState.NoReleasesPublished(
                                    currentVersion = currentVer,
                                    checkedAtLabel = nowLabel
                                )
                            }
                            chosen
                        } else {
                            val obj = JSONObject(bodyStr)
                            if (obj.optBoolean("draft", false)) {
                                return@withContext AppUpdateCheckState.NoReleasesPublished(
                                    currentVersion = currentVer,
                                    checkedAtLabel = nowLabel
                                )
                            }
                            parseReleaseObject(obj)
                        }

                        val isNewer = compareVersions(releaseInfo.tagName, currentVer) > 0
                        if (isNewer) {
                            if (releaseInfo.apkAsset == null) {
                                AppUpdateCheckState.Error(
                                    currentVersion = currentVer,
                                    message = "Update ${releaseInfo.tagName} is still being prepared. Please check again shortly."
                                )
                            } else {
                                AppUpdateCheckState.UpdateAvailable(
                                    currentVersion = currentVer,
                                    latestRelease = releaseInfo,
                                    checkedAtLabel = nowLabel
                                )
                            }
                        } else {
                            clearDownloadedUpdates(context)
                            AppUpdateCheckState.UpToDate(
                                currentVersion = currentVer,
                                latestRelease = releaseInfo,
                                checkedAtLabel = nowLabel
                            )
                        }
                    }
                    404 -> {
                        AppUpdateCheckState.NoReleasesPublished(
                            currentVersion = currentVer,
                            checkedAtLabel = nowLabel
                        )
                    }
                    403, 429 -> {
                        AppUpdateCheckState.Error(
                            currentVersion = currentVer,
                            message = "Update server is temporarily busy. Please try again in a few minutes."
                        )
                    }
                    else -> {
                        AppUpdateCheckState.Error(
                            currentVersion = currentVer,
                            message = "Could not check for updates (HTTP $code). Please try again later."
                        )
                    }
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            AppUpdateCheckState.Error(
                currentVersion = currentVer,
                message = "Could not connect to the update server. Check your internet connection and try again."
            )
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun buildInstallPermissionIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        }

    fun findCachedVerifiedApk(context: Context, release: GitHubReleaseInfo): File? {
        val asset = release.apkAsset ?: return null
        val updatesDir = File(context.filesDir, UPDATES_SUBDIR)
        if (!updatesDir.exists()) return null
        val safeName = sanitizeApkFileName(asset.name)
        val candidate = File(updatesDir, safeName)
        if (!candidate.exists() || !candidate.isFile) return null
        if (candidate.length() < MIN_VALID_APK_BYTES) return null
        if (asset.sizeBytes > 0L && candidate.length() != asset.sizeBytes) return null
        if (!hasZipApkHeader(candidate)) return null
        if (!verifyApkPackageArchive(context, candidate)) return null
        val expectedSha = asset.sha256Digest
        if (expectedSha != null) {
            val actualSha = computeSha256Hex(candidate)
            if (!expectedSha.equals(actualSha, ignoreCase = true)) return null
        }
        return candidate
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (AppUpdateDownloadState) -> Unit
    ): AppUpdateDownloadState = withContext(Dispatchers.IO) {
        val asset = release.apkAsset
            ?: return@withContext AppUpdateDownloadState.Failed("Update package is not available yet.")

        if (!isSafeHttpsDownloadUrl(asset.downloadUrl)) {
            return@withContext AppUpdateDownloadState.Failed("Invalid update package source.")
        }

        val updatesDir = File(context.filesDir, UPDATES_SUBDIR)
        val safeName = sanitizeApkFileName(asset.name)
        val finalFile = File(updatesDir, safeName)
        val partFile = File(updatesDir, "$safeName.part")

        findCachedVerifiedApk(context, release)?.let { cached ->
            return@withContext if (canInstallPackages(context)) {
                AppUpdateDownloadState.ReadyToInstall(cached, safeName)
            } else {
                AppUpdateDownloadState.NeedsInstallPermission(cached, safeName)
            }
        }

        // Clear any stale downloads, then recreate updatesDir before opening FileOutputStream
        val readyDir = prepareCleanUpdatesDirectory(updatesDir)
            ?: return@withContext AppUpdateDownloadState.Failed(
                "Could not prepare local storage folder for update download."
            )
        val readyPartFile = File(readyDir, "$safeName.part")

        return@withContext try {
            val expectedSha = asset.sha256Digest ?: release.checksumAssetUrl
                ?.takeIf { isSafeHttpsDownloadUrl(it) }
                ?.let { fetchExpectedSha256(it) }

            onProgress(
                AppUpdateDownloadState.Downloading(
                    bytesDownloaded = 0L,
                    totalBytes = asset.sizeBytes,
                    progressFraction = if (asset.sizeBytes > 0L) 0f else null
                )
            )

            val conn = openHttpsFollowingRedirects(asset.downloadUrl)
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    return@withContext AppUpdateDownloadState.Failed(
                        "Download failed (HTTP $code). Please try again."
                    )
                }

                val headerLength = conn.contentLengthLong.takeIf { it > 0L } ?: asset.sizeBytes
                var downloaded = 0L
                var lastEmitMs = 0L

                readyPartFile.parentFile?.mkdirs()
                conn.inputStream.use { input ->
                    FileOutputStream(readyPartFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val nowMs = System.currentTimeMillis()
                            if (nowMs - lastEmitMs >= 120L) {
                                lastEmitMs = nowMs
                                val fraction = if (headerLength > 0L) {
                                    (downloaded.toFloat() / headerLength.toFloat()).coerceIn(0f, 1f)
                                } else null
                                onProgress(
                                    AppUpdateDownloadState.Downloading(
                                        bytesDownloaded = downloaded,
                                        totalBytes = headerLength,
                                        progressFraction = fraction
                                    )
                                )
                            }
                        }
                        output.flush()
                    }
                }

                onProgress(
                    AppUpdateDownloadState.Downloading(
                        bytesDownloaded = downloaded,
                        totalBytes = headerLength.coerceAtLeast(downloaded),
                        progressFraction = 1f
                    )
                )
                onProgress(AppUpdateDownloadState.Verifying)

                if (downloaded < MIN_VALID_APK_BYTES ||
                    (headerLength > 0L && downloaded != headerLength) ||
                    !hasZipApkHeader(readyPartFile)
                ) {
                    readyPartFile.delete()
                    return@withContext AppUpdateDownloadState.Failed(
                        "Downloaded update file was incomplete or corrupted. Please try again."
                    )
                }

                if (expectedSha != null) {
                    val actualSha = computeSha256Hex(readyPartFile)
                    if (!expectedSha.equals(actualSha, ignoreCase = true)) {
                        readyPartFile.delete()
                        return@withContext AppUpdateDownloadState.Failed(
                            "Security verification failed for update package. Please try again."
                        )
                    }
                }

                if (!verifyApkPackageArchive(context, readyPartFile)) {
                    readyPartFile.delete()
                    return@withContext AppUpdateDownloadState.Failed(
                        "Update package is incompatible with this app installation."
                    )
                }

                if (finalFile.exists()) finalFile.delete()
                if (!readyPartFile.renameTo(finalFile)) {
                    readyPartFile.copyTo(finalFile, overwrite = true)
                    readyPartFile.delete()
                }

                if (canInstallPackages(context)) {
                    AppUpdateDownloadState.ReadyToInstall(finalFile, safeName)
                } else {
                    AppUpdateDownloadState.NeedsInstallPermission(finalFile, safeName)
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            readyPartFile.delete()
            partFile.delete()
            throw e
        } catch (e: Exception) {
            Log.e("GitHubUpdateManager", "Update APK download failed", e)
            readyPartFile.delete()
            partFile.delete()
            val message = when (e) {
                is java.net.UnknownHostException ->
                    "No internet connection. Please connect to Wi-Fi or mobile data and retry."
                is java.net.SocketTimeoutException ->
                    "Download timed out. Please check your connection and retry."
                is javax.net.ssl.SSLException ->
                    "Secure connection interrupted. Check your network and retry."
                else ->
                    "Could not download update (${e.javaClass.simpleName}). Please retry."
            }
            AppUpdateDownloadState.Failed(message)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> = runCatching {
        require(apkFile.exists() && apkFile.isFile) { "Update package file missing" }
        if (!canInstallPackages(context)) {
            error("Install permission is required")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
        }
        context.startActivity(intent)
    }

    fun clearDownloadedUpdates(context: Context) {
        File(context.filesDir, UPDATES_SUBDIR).deleteRecursively()
    }

    internal fun prepareCleanUpdatesDirectory(updatesDir: File): File? {
        if (updatesDir.exists()) {
            updatesDir.listFiles()?.forEach { child ->
                child.deleteRecursively()
            }
        }
        return if (updatesDir.exists() || updatesDir.mkdirs()) updatesDir else null
    }

    internal fun sanitizeApkFileName(rawName: String): String {
        val cleaned = rawName.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
    }

    internal fun isSafeHttpsDownloadUrl(url: String): Boolean {
        val parsed = runCatching { URL(url.trim()) }.getOrNull() ?: return false
        if (!parsed.protocol.equals("https", ignoreCase = true)) return false
        val host = parsed.host.lowercase(Locale.ROOT)
        return host == "github.com" ||
            host.endsWith(".github.com") ||
            host.endsWith(".githubusercontent.com")
    }

    internal fun hasZipApkHeader(file: File): Boolean = try {
        FileInputStream(file).use { fis ->
            val header = ByteArray(4)
            val count = fis.read(header)
            count == 4 &&
                header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }
    } catch (_: Exception) {
        false
    }

    internal fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun verifyApkPackageArchive(context: Context, apkFile: File): Boolean {
        val pm = context.packageManager
        val info: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
        } ?: return false

        if (info.packageName != context.packageName) return false
        return PackageInfoCompat.getLongVersionCode(info) >= currentInstalledVersionCode().toLong()
    }

    private fun fetchExpectedSha256(url: String): String? = try {
        val conn = openHttpsFollowingRedirects(url)
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            parseSha256Hex(text)
        } finally {
            conn.disconnect()
        }
    } catch (_: Exception) {
        null
    }

    private fun openHttpsFollowingRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            val urlObj = URL(currentUrl)
            require(urlObj.protocol.equals("https", ignoreCase = true)) {
                "Only HTTPS update URLs are allowed"
            }
            val conn = (urlObj.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 45_000
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", "KiranaFlow-Android-Updater/${currentInstalledVersion()}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location").orEmpty()
                conn.disconnect()
                require(location.isNotBlank()) { "Redirect missing Location header" }
                val nextUrl = URL(urlObj, location).toString()
                require(nextUrl.startsWith("https://", ignoreCase = true)) {
                    "Refusing insecure redirect"
                }
                currentUrl = nextUrl
            } else {
                return conn
            }
        }
        error("Too many redirects while downloading update")
    }
}
