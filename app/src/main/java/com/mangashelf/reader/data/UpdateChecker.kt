package com.mangashelf.reader.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val version: String,
    val notes: String,
    val downloadUrl: String,
    val pageUrl: String,
)

sealed interface UpdateResult {
    /** [info] is null when the app is already up to date. */
    data class Success(val info: UpdateInfo?) : UpdateResult
    data class Failure(val message: String) : UpdateResult
}

/**
 * Checks the GitHub releases of this project for a newer version.
 *
 * The JSON API is tried first (it also carries the release notes), but it is rate
 * limited for anonymous clients (60 requests / hour / IP). When it fails, the
 * release page redirect (`/releases/latest` -> `/releases/tag/<tag>`) is used as
 * a fallback, which has no such limit.
 */
object UpdateChecker {

    private const val RELEASES_LATEST_PAGE = "https://github.com/NILNILL/MangaShelf/releases/latest"
    private const val TIMEOUT_MS = 12000

    suspend fun check(apiUrl: String, currentVersion: String): UpdateResult =
        withContext(Dispatchers.IO) {
            if (apiUrl.isBlank()) return@withContext UpdateResult.Failure("当前版本不支持在线更新")

            val apiAttempt = runCatching { fromApi(apiUrl, currentVersion) }
            apiAttempt.getOrNull()?.let { return@withContext it }

            val pageAttempt = runCatching { fromReleasePage(currentVersion) }
            pageAttempt.getOrNull() ?: UpdateResult.Failure(
                pageAttempt.exceptionOrNull()?.message
                    ?: apiAttempt.exceptionOrNull()?.message
                    ?: "网络请求失败",
            )
        }

    private fun fromApi(apiUrl: String, currentVersion: String): UpdateResult {
        val connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "MangaShelf")
        }
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("GitHub API 返回 $code")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim().removePrefix("v").removePrefix("V")
            if (tag.isBlank() || compareVersions(tag, currentVersion) <= 0) {
                return UpdateResult.Success(null)
            }

            var apkUrl = ""
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (index in 0 until assets.length()) {
                    val asset = assets.optJSONObject(index) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        break
                    }
                }
            }
            val pageUrl = json.optString("html_url")
            return UpdateResult.Success(
                UpdateInfo(
                    version = tag,
                    notes = json.optString("body").take(2000).trim(),
                    downloadUrl = apkUrl.ifBlank { pageUrl },
                    pageUrl = pageUrl,
                ),
            )
        } finally {
            connection.disconnect()
        }
    }

    /** Fallback: follow the "latest release" redirect and read the tag from its Location. */
    private fun fromReleasePage(currentVersion: String): UpdateResult {
        val connection = (URL(RELEASES_LATEST_PAGE).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            // Read the redirect manually: HttpURLConnection.getURL() is not
            // guaranteed to expose the final URL on every Android version.
            instanceFollowRedirects = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", "MangaShelf")
        }
        try {
            val code = connection.responseCode
            val location = connection.getHeaderField("Location")
            if (code !in 300..399 || location.isNullOrBlank()) {
                throw IllegalStateException("发布页返回 $code")
            }
            val target = if (location.startsWith("http")) {
                location
            } else {
                "https://github.com$location"
            }
            val tag = target.substringAfterLast("/releases/tag/", "")
                .substringBefore('?')
                .trim()
            if (tag.isBlank()) throw IllegalStateException("无法解析最新版本")
            val version = tag.removePrefix("v").removePrefix("V")
            return if (compareVersions(version, currentVersion) > 0) {
                UpdateResult.Success(
                    UpdateInfo(
                        version = version,
                        notes = "",
                        downloadUrl = target,
                        pageUrl = target,
                    ),
                )
            } else {
                UpdateResult.Success(null)
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Numeric compare for versions like "1.3.0" / "v1.3.1". */
    fun compareVersions(a: String, b: String): Int {
        val left = parts(a)
        val right = parts(b)
        for (index in 0 until maxOf(left.size, right.size)) {
            val x = left.getOrElse(index) { 0 }
            val y = right.getOrElse(index) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    private fun parts(version: String): List<Int> {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        return cleaned.split('.').map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }
}
