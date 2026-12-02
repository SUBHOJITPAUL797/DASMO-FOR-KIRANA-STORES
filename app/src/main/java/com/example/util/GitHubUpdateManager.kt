package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class GitHubReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val contentType: String
) {
    val isApk: Boolean
        get() = name.endsWith(".apk", ignoreCase = true) ||
            contentType.equals("application/vnd.android.package-archive", ignoreCase = true)

    val formattedSize: String
        get() = when {
            sizeBytes <= 0L -> "Release package"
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
    val allAssets: List<GitHubReleaseAsset>
)

sealed interface AppUpdateCheckState {
    data object Idle : AppUpdateCheckState
    data class Checking(val repoSlug: String) : AppUpdateCheckState
    data class NeedsRepoSetup(
        val currentVersion: String,
        val hint: String = "Add your GitHub repository (owner/repo) to fetch releases automatically."
    ) : AppUpdateCheckState
    data class UpToDate(
        val currentVersion: String,
        val latestRelease: GitHubReleaseInfo,
        val repoSlug: String,
        val checkedAtLabel: String
    ) : AppUpdateCheckState
    data class UpdateAvailable(
        val currentVersion: String,
        val latestRelease: GitHubReleaseInfo,
        val repoSlug: String,
        val checkedAtLabel: String
    ) : AppUpdateCheckState
    data class NoReleasesPublished(
        val currentVersion: String,
        val repoSlug: String,
        val repoReleasesUrl: String
    ) : AppUpdateCheckState
    data class Error(
        val currentVersion: String,
        val repoSlug: String,
        val message: String
    ) : AppUpdateCheckState
}

object GitHubUpdateManager {

    private const val PREFS_NAME = "kiranaflow_github_updater_prefs"
    private const val KEY_REPO_SLUG = "github_repo_slug"
    private const val KEY_AUTO_CHECK_STARTUP = "auto_check_on_startup"
    private const val KEY_INCLUDE_PRERELEASES = "include_prereleases"
    private const val KEY_LAST_CHECK_TIME = "last_check_time_label"

    // Default placeholder repository slug until the shop owner configures their official GitHub repo
    const val DEFAULT_PLACEHOLDER_REPO = ""

    fun currentInstalledVersion(): String = BuildConfig.VERSION_NAME

    fun currentInstalledVersionCode(): Int = BuildConfig.VERSION_CODE

    fun getConfiguredRepoSlug(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_REPO_SLUG, DEFAULT_PLACEHOLDER_REPO)?.trim().orEmpty()
    }

    fun saveRepoConfiguration(
        context: Context,
        rawRepoInput: String,
        autoCheckOnStartup: Boolean,
        includePrereleases: Boolean
    ): String {
        val normalized = normalizeRepoSlug(rawRepoInput)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REPO_SLUG, normalized)
            .putBoolean(KEY_AUTO_CHECK_STARTUP, autoCheckOnStartup)
            .putBoolean(KEY_INCLUDE_PRERELEASES, includePrereleases)
            .apply()
        return normalized
    }

    fun isAutoCheckEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_CHECK_STARTUP, true)

    fun isIncludePrereleases(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_INCLUDE_PRERELEASES, false)

    fun getLastCheckedLabel(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_CHECK_TIME, "Never checked") ?: "Never checked"

    private fun saveLastCheckedLabel(context: Context, label: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_CHECK_TIME, label)
            .apply()
    }

    /**
     * Accepts either "owner/repo", "https://github.com/owner/repo", or "https://github.com/owner/repo/releases"
     * and returns clean "owner/repo".
     */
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
     * Parses semantic version tags like "v1.2.0", "1.2.0-beta1", "v2.0" and returns
     * positive if remoteVersion > localVersion, 0 if equal, negative if remoteVersion < localVersion.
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
        return 0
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

    fun parseReleaseJson(jsonString: String): GitHubReleaseInfo {
        val obj = JSONObject(jsonString)
        val rawTag = obj.optString("tag_name", "").ifBlank { obj.optString("name", "v1.0.0") }
        val cleanVer = rawTag.removePrefix("v").removePrefix("V").ifBlank { rawTag }
        val title = obj.optString("name", "").ifBlank { "Release $rawTag" }
        val body = obj.optString("body", "").ifBlank {
            "Performance improvements, smoother billing animations, and stability updates."
        }
        val htmlUrl = obj.optString("html_url", "")
        val publishedRaw = obj.optString("published_at", "")
        val publishedFormatted = publishedRaw.substringBefore("T").ifBlank { "Recent release" }
        val isPrerelease = obj.optBoolean("prerelease", false)

        val assetsArray = obj.optJSONArray("assets") ?: JSONArray()
        val parsedAssets = mutableListOf<GitHubReleaseAsset>()
        for (i in 0 until assetsArray.length()) {
            val assetObj = assetsArray.optJSONObject(i) ?: continue
            val name = assetObj.optString("name", "")
            val downloadUrl = assetObj.optString("browser_download_url", "")
            val size = assetObj.optLong("size", 0L)
            val contentType = assetObj.optString("content_type", "")
            if (name.isNotBlank() && downloadUrl.isNotBlank()) {
                parsedAssets.add(
                    GitHubReleaseAsset(
                        name = name,
                        downloadUrl = downloadUrl,
                        sizeBytes = size,
                        contentType = contentType
                    )
                )
            }
        }

        val apkAsset = parsedAssets.firstOrNull { it.isApk }
        return GitHubReleaseInfo(
            tagName = rawTag,
            cleanVersion = cleanVer,
            releaseTitle = title,
            releaseNotes = body,
            publishedAt = publishedFormatted,
            htmlUrl = htmlUrl,
            isPrerelease = isPrerelease,
            apkAsset = apkAsset,
            allAssets = parsedAssets
        )
    }

    suspend fun checkForUpdates(
        context: Context,
        overrideRepoInput: String? = null,
        includePrereleasesOverride: Boolean? = null
    ): AppUpdateCheckState = withContext(Dispatchers.IO) {
        val currentVer = currentInstalledVersion()
        val rawRepo = overrideRepoInput ?: getConfiguredRepoSlug(context)
        val repoSlug = normalizeRepoSlug(rawRepo)
        val includePrereleases = includePrereleasesOverride ?: isIncludePrereleases(context)

        if (repoSlug.isBlank() || !isValidRepoSlug(repoSlug)) {
            return@withContext AppUpdateCheckState.NeedsRepoSetup(
                currentVersion = currentVer
            )
        }

        val endpoint = if (includePrereleases) {
            "https://api.github.com/repos/$repoSlug/releases?per_page=5"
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
                val nowLabel = BarcodeAndReceiptUtils.formatDateTime(java.util.Date())
                saveLastCheckedLabel(context, nowLabel)

                when (code) {
                    200 -> {
                        val bodyStr = conn.inputStream.bufferedReader().use { it.readText() }
                        val releaseInfo = if (includePrereleases) {
                            val arr = JSONArray(bodyStr)
                            if (arr.length() == 0) {
                                return@withContext AppUpdateCheckState.NoReleasesPublished(
                                    currentVersion = currentVer,
                                    repoSlug = repoSlug,
                                    repoReleasesUrl = "https://github.com/$repoSlug/releases"
                                )
                            }
                            parseReleaseJson(arr.getJSONObject(0).toString())
                        } else {
                            parseReleaseJson(bodyStr)
                        }

                        val isNewer = compareVersions(releaseInfo.tagName, currentVer) > 0
                        if (isNewer) {
                            AppUpdateCheckState.UpdateAvailable(
                                currentVersion = currentVer,
                                latestRelease = releaseInfo,
                                repoSlug = repoSlug,
                                checkedAtLabel = nowLabel
                            )
                        } else {
                            AppUpdateCheckState.UpToDate(
                                currentVersion = currentVer,
                                latestRelease = releaseInfo,
                                repoSlug = repoSlug,
                                checkedAtLabel = nowLabel
                            )
                        }
                    }
                    404 -> {
                        AppUpdateCheckState.NoReleasesPublished(
                            currentVersion = currentVer,
                            repoSlug = repoSlug,
                            repoReleasesUrl = "https://github.com/$repoSlug/releases"
                        )
                    }
                    403 -> {
                        AppUpdateCheckState.Error(
                            currentVersion = currentVer,
                            repoSlug = repoSlug,
                            message = "GitHub API rate limit reached. Please try again in a few minutes or open the GitHub Releases page directly."
                        )
                    }
                    else -> {
                        AppUpdateCheckState.Error(
                            currentVersion = currentVer,
                            repoSlug = repoSlug,
                            message = "GitHub returned HTTP $code. Verify that '$repoSlug' is a public repository."
                        )
                    }
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            AppUpdateCheckState.Error(
                currentVersion = currentVer,
                repoSlug = repoSlug,
                message = "Could not connect to GitHub (${e.localizedMessage ?: "Check internet connection"})."
            )
        }
    }

    fun buildSampleReleasePreview(repoSlug: String): GitHubReleaseInfo {
        val cleanSlug = normalizeRepoSlug(repoSlug).ifBlank { "your-org/kiranaflow-pos" }
        return GitHubReleaseInfo(
            tagName = "v1.4.0",
            cleanVersion = "1.4.0",
            releaseTitle = "KiranaFlow v1.4.0 • Smart Loose Barcode & Speed Boost",
            releaseNotes = "• Instant pre-packed barcode scanning for Potatoes, Onions & Loose items\n• Multi-sticker A4/Thermal batch sheet printing\n• 100% local Room SQLite speed with automatic UPI QR checkout\n• Enhanced animations & quick-commerce UI",
            publishedAt = "Preview Mode",
            htmlUrl = "https://github.com/$cleanSlug/releases",
            isPrerelease = false,
            apkAsset = GitHubReleaseAsset(
                name = "KiranaFlow-v1.4.0-release.apk",
                downloadUrl = "https://github.com/$cleanSlug/releases/latest",
                sizeBytes = 14_850_000L,
                contentType = "application/vnd.android.package-archive"
            ),
            allAssets = emptyList()
        )
    }

    fun openUrlInBrowser(context: Context, url: String) {
        val cleanUrl = url.trim().ifBlank { "https://github.com" }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }
}
