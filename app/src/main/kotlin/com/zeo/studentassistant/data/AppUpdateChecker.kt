package com.zeo.studentassistant.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?,
    val releaseNotes: String,
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Unavailable(val message: String) : UpdateCheckResult
}

@Singleton
class AppUpdateChecker @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun currentVersionName(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.1.0"
    } catch (_: Exception) {
        "0.1.0"
    }

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val current = currentVersionName()
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "StudentAssistant-Android/$current")
            }
            val code = connection.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.Unavailable("No published releases found yet.")
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Unavailable("Update check returned HTTP $code.")
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim()
            val htmlUrl = json.optString("html_url").trim()
            if (tag.isBlank() || htmlUrl.isBlank()) {
                return@withContext UpdateCheckResult.Unavailable("Latest release metadata is incomplete.")
            }
            val apkUrl = findApkAssetUrl(json.optJSONArray("assets"))
            val notes = json.optString("body").trim().take(600)
            if (isNewerVersion(latestTag = tag, currentVersion = current)) {
                UpdateCheckResult.UpdateAvailable(
                    AppUpdateInfo(
                        currentVersion = current,
                        latestVersion = tag.removePrefix("v").removePrefix("V"),
                        releaseUrl = htmlUrl,
                        apkDownloadUrl = apkUrl,
                        releaseNotes = notes,
                    ),
                )
            } else {
                UpdateCheckResult.UpToDate(current)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Unavailable(e.message ?: "Couldn't check for updates.")
        } finally {
            connection?.disconnect()
        }
    }

    private fun findApkAssetUrl(assets: JSONArray?): String? {
        if (assets == null) return null
        for (i in 0 until assets.length()) {
            val obj = assets.optJSONObject(i) ?: continue
            val name = obj.optString("name")
            val url = obj.optString("browser_download_url")
            if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) return url
        }
        return null
    }

    companion object {
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/christianrzr/student_only/releases/latest"

        fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
            val latest = parseParts(latestTag)
            val current = parseParts(currentVersion)
            if (latest.isEmpty() || current.isEmpty()) return false
            val maxLen = maxOf(latest.size, current.size)
            for (i in 0 until maxLen) {
                val l = latest.getOrElse(i) { 0 }
                val c = current.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
            return false
        }

        private fun parseParts(raw: String): List<Int> = raw
            .trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .split('.')
            .mapNotNull { it.toIntOrNull() }
    }
}
