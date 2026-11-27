package com.ironlog.app.util

import com.ironlog.app.data.backup.ExerciseBackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.util.Base64
import java.util.Locale

data class CloudPublishSummary(
    val datedFileName: String,
    val exerciseCount: Int
)

object ExerciseCloudSync {

    fun encodeGitHubPathSegment(segment: String): String {
        return URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
    }

    suspend fun fetchLatestExercisesJson(
        repoSlug: String = AppUpdater.DEFAULT_REPO_SLUG
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = AppUpdater.normalizeRepoSlug(repoSlug)
                .ifBlank { AppUpdater.DEFAULT_REPO_SLUG }
            require(AppUpdater.isValidRepoSlug(cleanRepo)) {
                "Invalid repository format. Use owner/repo"
            }

            // 1. Try GitHub Contents API first for zero CDN cache lag
            val apiUrl = "https://api.github.com/repos/$cleanRepo/contents/exercise_backups/latest.json?ref=main"
            val apiAttempt = runCatching {
                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    setRequestProperty("Accept", "application/vnd.github.raw+json")
                    setRequestProperty("User-Agent", "IronLog-Android")
                }
                val code = conn.responseCode
                if (code in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    error("GitHub API HTTP $code")
                }
            }
            if (apiAttempt.isSuccess) {
                return@runCatching apiAttempt.getOrThrow()
            }

            // 2. Fallback to raw.githubusercontent.com
            val rawUrl = "https://raw.githubusercontent.com/$cleanRepo/main/exercise_backups/latest.json?t=${System.currentTimeMillis()}"
            val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "IronLog-Android")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Could not download latest exercises (HTTP $code)")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        }
    }

    suspend fun publishExercisesToGitHub(
        repoSlug: String,
        token: String,
        json: String,
        exerciseCount: Int,
        date: LocalDate = LocalDate.now()
    ): Result<CloudPublishSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = AppUpdater.normalizeRepoSlug(repoSlug)
                .ifBlank { AppUpdater.DEFAULT_REPO_SLUG }
            val cleanToken = token.trim()
            require(AppUpdater.isValidRepoSlug(cleanRepo)) {
                "Invalid repository format. Use owner/repo"
            }
            require(cleanToken.isNotEmpty()) {
                "GitHub Admin Token is required"
            }

            // 1. List existing files & SHAs in exercise_backups/
            val shaByLowerName = linkedMapOf<String, String>()
            val existingNames = linkedSetOf<String>()
            val listUrl = "https://api.github.com/repos/$cleanRepo/contents/exercise_backups?ref=main"
            val listConn = (URL(listUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("Authorization", "Bearer $cleanToken")
                setRequestProperty("User-Agent", "IronLog-Android")
            }
            val listCode = listConn.responseCode
            if (listCode in 200..299) {
                val body = listConn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val name = obj.optString("name", "")
                    val sha = obj.optString("sha", "")
                    if (name.isNotEmpty()) {
                        existingNames.add(name)
                        if (sha.isNotEmpty()) {
                            shaByLowerName[name.lowercase(Locale.US)] = sha
                        }
                    }
                }
            } else if (listCode != 404) {
                val errBody = listConn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                error("GitHub error HTTP $listCode: ${extractGitHubMessage(errBody)}")
            }

            // 2. Pick a fresh dated filename (never overwriting original.json or prior dated snapshots)
            val datedFileName = ExerciseBackupManager.buildDatedFileName(date, existingNames)
            val contentBase64 = Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))

            // 3. Commit dated snapshot
            putGitHubFile(
                repoSlug = cleanRepo,
                token = cleanToken,
                fileName = datedFileName,
                contentBase64 = contentBase64,
                commitMessage = "Add $datedFileName ($exerciseCount exercises)",
                existingSha = null
            )

            // 4. Update latest.json pointer so all users can sync with 1 tap
            putGitHubFile(
                repoSlug = cleanRepo,
                token = cleanToken,
                fileName = "latest.json",
                contentBase64 = contentBase64,
                commitMessage = "Update latest.json from $datedFileName",
                existingSha = shaByLowerName["latest.json"]
            )

            CloudPublishSummary(
                datedFileName = datedFileName,
                exerciseCount = exerciseCount
            )
        }
    }

    private fun putGitHubFile(
        repoSlug: String,
        token: String,
        fileName: String,
        contentBase64: String,
        commitMessage: String,
        existingSha: String?
    ) {
        val encodedName = encodeGitHubPathSegment(fileName)
        val url = "https://api.github.com/repos/$repoSlug/contents/exercise_backups/$encodedName"
        val payload = JSONObject().apply {
            put("message", commitMessage)
            put("content", contentBase64)
            put("branch", "main")
            if (!existingSha.isNullOrBlank()) {
                put("sha", existingSha)
            }
        }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("User-Agent", "IronLog-Android")
        }
        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) {
            val errBody = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            error("Failed uploading $fileName (HTTP $code): ${extractGitHubMessage(errBody)}")
        }
    }

    private fun extractGitHubMessage(raw: String): String {
        return runCatching {
            JSONObject(raw).optString("message", raw).ifBlank { raw }
        }.getOrDefault(raw).take(140)
    }
}
