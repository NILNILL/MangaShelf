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

/** Checks the GitHub releases of this project for a newer version. */
object UpdateChecker {

    suspend fun check(apiUrl: String, currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        if (apiUrl.isBlank()) return@withContext null
        runCatching {
            val connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MangaShelf")
            }
            try {
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name")
                    .removePrefix("v")
                    .removePrefix("V")
                    .trim()
                if (tag.isBlank() || compareVersions(tag, currentVersion) <= 0) {
                    return@runCatching null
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
                UpdateInfo(
                    version = tag,
                    notes = json.optString("body").take(2000).trim(),
                    downloadUrl = apkUrl.ifBlank { pageUrl },
                    pageUrl = pageUrl,
                )
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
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
