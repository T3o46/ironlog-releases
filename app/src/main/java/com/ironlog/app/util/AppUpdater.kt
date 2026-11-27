package com.ironlog.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val versionCode: Int,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long
)

sealed class UpdateCheckResult {
    data class UpToDate(val currentVersionCode: Int, val currentVersionName: String) : UpdateCheckResult()
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

private data class GitHubReleaseDto(
    @SerializedName("tag_name") val tagName: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("body") val body: String? = null,
    @SerializedName("assets") val assets: List<GitHubAssetDto>? = null
)

private data class GitHubAssetDto(
    @SerializedName("name") val name: String? = null,
    @SerializedName("browser_download_url") val downloadUrl: String? = null,
    @SerializedName("size") val size: Long = 0L
)

object AppUpdater {

    // Pre-filled once GitHub repository is connected (can also be changed anytime in Profile → App Updates)
    const val DEFAULT_REPO_SLUG: String = "T3o46/ironlog-releases"

    private val REPO_SLUG_REGEX = Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$""")

    fun normalizeRepoSlug(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')
        return trimmed
    }

    fun isValidRepoSlug(raw: String): Boolean {
        return REPO_SLUG_REGEX.matches(normalizeRepoSlug(raw))
    }

    /**
     * Extracts an integer versionCode from GitHub release tags such as:
     * - "v1.0.5+5" -> 5
     * - "build-12" -> 12
     * - "v7" -> 7
     * - "v1.0.4" -> 4
     */
    fun parseVersionCodeFromTag(tag: String): Int? {
        val clean = tag.trim()
        if (clean.isEmpty()) return null

        // 1. Explicit +N build number (e.g. v1.0.5+5)
        Regex("""\+(\d+)""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }

        // 2. Explicit build-N / bN (e.g. build-5)
        Regex("""(?:build|b)[-_]?(\d+)""", RegexOption.IGNORE_CASE)
            .find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }

        // 3. Simple vN tag (e.g. v3)
        Regex("""^v?(\d+)$""", RegexOption.IGNORE_CASE)
            .find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }

        // 4. Semver-like v1.0.N -> use last numeric component
        Regex("""(\d+)$""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }

        return null
    }

    suspend fun checkLatestRelease(
        repoSlug: String,
        currentVersionCode: Int,
        currentVersionName: String
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanRepo = normalizeRepoSlug(repoSlug)
        if (!isValidRepoSlug(cleanRepo)) {
            return@withContext UpdateCheckResult.Error("Enter a valid GitHub repo (owner/repo).")
        }

        val url = URL("https://api.github.com/repos/$cleanRepo/releases/latest")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "IronLog-Android-Updater")
        }

        try {
            val code = conn.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.Error("No releases found yet for $cleanRepo.")
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub returned HTTP $code.")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val dto = Gson().fromJson(body, GitHubReleaseDto::class.java)
                ?: return@withContext UpdateCheckResult.Error("Invalid response from GitHub.")

            val tag = dto.tagName.orEmpty().trim()
            val remoteVersionCode = parseVersionCodeFromTag(tag)
                ?: return@withContext UpdateCheckResult.Error("Could not read version number from tag '$tag'.")

            val apkAsset = dto.assets.orEmpty().firstOrNull { asset ->
                asset.name.orEmpty().endsWith(".apk", ignoreCase = true) &&
                    !asset.downloadUrl.isNullOrBlank()
            } ?: return@withContext UpdateCheckResult.Error("Latest release ($tag) does not contain an APK file.")

            if (remoteVersionCode <= currentVersionCode) {
                UpdateCheckResult.UpToDate(currentVersionCode, currentVersionName)
            } else {
                UpdateCheckResult.UpdateAvailable(
                    ReleaseInfo(
                        tagName = tag,
                        versionCode = remoteVersionCode,
                        title = dto.name.orEmpty().ifBlank { "IronLog $tag" },
                        releaseNotes = dto.body.orEmpty().trim(),
                        apkDownloadUrl = apkAsset.downloadUrl!!,
                        apkFileName = apkAsset.name.orEmpty().ifBlank { "ironlog-update.apk" },
                        apkSizeBytes = apkAsset.size
                    )
                )
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Network error checking updates.")
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val targetFile = File(updatesDir, "ironlog-update.apk")
            if (targetFile.exists()) targetFile.delete()

            var currentUrl = downloadUrl
            var conn: HttpURLConnection? = null
            var redirects = 0

            while (redirects < 6) {
                val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "IronLog-Android-Updater")
                }
                val status = c.responseCode
                if (status in listOf(301, 302, 303, 307, 308)) {
                    val loc = c.getHeaderField("Location")
                    c.disconnect()
                    if (loc.isNullOrBlank()) throw IllegalStateException("Redirect missing Location header")
                    currentUrl = loc
                    redirects++
                } else {
                    conn = c
                    break
                }
            }

            val finalConn = conn ?: throw IllegalStateException("Too many redirects downloading APK")
            try {
                if (finalConn.responseCode !in 200..299) {
                    throw IllegalStateException("Download failed (HTTP ${finalConn.responseCode})")
                }
                val totalBytes = finalConn.contentLengthLong
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)

                finalConn.inputStream.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                onProgress(1f)
                targetFile
            } finally {
                finalConn.disconnect()
            }
        }
    }

    /**
     * Launches Android's native package installer for the downloaded APK.
     * Returns true if the install prompt was launched, or false if the user was sent to
     * Android Settings to allow IronLog to install updates once.
     */
    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }

    fun formatSizeMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }
}
