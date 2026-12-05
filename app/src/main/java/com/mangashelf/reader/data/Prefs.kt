package com.mangashelf.reader.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.mangaDataStore by preferencesDataStore(name = "manga_prefs")

/**
 * All persistent app state: registered library folders, reader preferences,
 * reading positions and the last browsed location.
 */
class Prefs(context: Context) {

    private val dataStore = context.applicationContext.mangaDataStore

    private object Keys {
        val ROOTS = stringPreferencesKey("roots")
        val CURRENT_ROOT = stringPreferencesKey("current_root")
        val LOCATION = stringPreferencesKey("location")
        val SORT_MODE = stringPreferencesKey("sort_mode")
        val READER_MODE = stringPreferencesKey("reader_mode")
        val NIGHT_DIM = floatPreferencesKey("night_dim")
        val PROGRESS = stringPreferencesKey("progress")
        val NOVEL_THEME = stringPreferencesKey("novel_theme")
        val APP_THEME = stringPreferencesKey("app_theme")
        val AUTO_NOMEDIA = booleanPreferencesKey("auto_nomedia")
        val SKIPPED_VERSION = stringPreferencesKey("skipped_version")

        /** v1.0.0 stored a single tree uri here; migrated once into [ROOTS]. */
        val LEGACY_TREE_URI = stringPreferencesKey("tree_uri")
    }

    val roots: Flow<List<RootFolder>> = dataStore.data.map { decodeRoots(it[Keys.ROOTS]) }

    val currentRootUri: Flow<Uri?> = dataStore.data.map { prefs ->
        prefs[Keys.CURRENT_ROOT]?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }

    val location: Flow<LibraryLocation?> = dataStore.data.map { decodeLocation(it[Keys.LOCATION]) }

    val sortMode: Flow<SortMode> = dataStore.data.map { SortMode.fromKey(it[Keys.SORT_MODE]) }

    val readerMode: Flow<ReaderMode> = dataStore.data.map { ReaderMode.fromKey(it[Keys.READER_MODE]) }

    val nightDim: Flow<Float> = dataStore.data.map { it[Keys.NIGHT_DIM] ?: 0f }

    val novelTheme: Flow<NovelTheme> = dataStore.data.map { NovelTheme.fromKey(it[Keys.NOVEL_THEME]) }

    val appTheme: Flow<AppTheme> = dataStore.data.map { AppTheme.fromKey(it[Keys.APP_THEME]) }

    val autoNomedia: Flow<Boolean> = dataStore.data.map { it[Keys.AUTO_NOMEDIA] ?: true }

    val skippedVersion: Flow<String> = dataStore.data.map { it[Keys.SKIPPED_VERSION] ?: "" }

    val progress: Flow<Map<String, ReadingProgress>> = dataStore.data.map { decodeProgress(it[Keys.PROGRESS]) }

    suspend fun legacyTreeUri(): Uri? {
        val raw = dataStore.data.map { it[Keys.LEGACY_TREE_URI] }.first()
        return raw?.takeIf { it.isNotBlank() }?.let(Uri::parse)
    }

    suspend fun clearLegacyTreeUri() {
        dataStore.edit { it.remove(Keys.LEGACY_TREE_URI) }
    }

    suspend fun setRoots(roots: List<RootFolder>) {
        dataStore.edit { it[Keys.ROOTS] = encodeRoots(roots) }
    }

    suspend fun setCurrentRoot(uri: Uri?) {
        dataStore.edit { prefs ->
            if (uri == null) prefs.remove(Keys.CURRENT_ROOT) else prefs[Keys.CURRENT_ROOT] = uri.toString()
        }
    }

    suspend fun setLocation(location: LibraryLocation) {
        dataStore.edit { it[Keys.LOCATION] = encodeLocation(location) }
    }

    suspend fun setSortMode(mode: SortMode) {
        dataStore.edit { it[Keys.SORT_MODE] = mode.key }
    }

    suspend fun setReaderMode(mode: ReaderMode) {
        dataStore.edit { it[Keys.READER_MODE] = mode.key }
    }

    suspend fun setNightDim(value: Float) {
        dataStore.edit { it[Keys.NIGHT_DIM] = value.coerceIn(0f, 0.85f) }
    }

    suspend fun setNovelTheme(theme: NovelTheme) {
        dataStore.edit { it[Keys.NOVEL_THEME] = theme.key }
    }

    suspend fun setAppTheme(theme: AppTheme) {
        dataStore.edit { it[Keys.APP_THEME] = theme.key }
    }

    suspend fun setSkippedVersion(version: String) {
        dataStore.edit { it[Keys.SKIPPED_VERSION] = version }
    }

    suspend fun setAutoNomedia(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_NOMEDIA] = enabled }
    }

    suspend fun saveProgress(path: String, progress: ReadingProgress) {
        dataStore.edit { prefs ->
            val map = decodeProgress(prefs[Keys.PROGRESS]).toMutableMap()
            map[path] = progress
            if (map.size > MAX_PROGRESS_ENTRIES) {
                val keep = map.entries
                    .sortedByDescending { it.value.updatedAt }
                    .take(MAX_PROGRESS_ENTRIES)
                map.clear()
                keep.forEach { map[it.key] = it.value }
            }
            prefs[Keys.PROGRESS] = encodeProgress(map)
        }
    }

    // ------------------------------------------------------------- decoding

    private fun decodeRoots(raw: String?): List<RootFolder> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val uri = item.optString("uri").takeIf { it.isNotBlank() } ?: continue
                    add(RootFolder(Uri.parse(uri), item.optString("name", "")))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeRoots(roots: List<RootFolder>): String {
        val array = JSONArray()
        roots.forEach { root ->
            array.put(JSONObject().put("uri", root.uri.toString()).put("name", root.name))
        }
        return array.toString()
    }

    private fun decodeLocation(raw: String?): LibraryLocation? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val json = JSONObject(raw)
            val root = json.optString("root")
            if (root.isBlank()) return@runCatching null
            val crumbsArray = json.optJSONArray("crumbs") ?: JSONArray()
            val crumbs = buildList {
                for (i in 0 until crumbsArray.length()) {
                    val item = crumbsArray.optJSONObject(i) ?: continue
                    add(
                        Crumb(
                            docId = item.optString("docId"),
                            name = item.optString("name"),
                            relativePath = item.optString("path"),
                        ),
                    )
                }
            }
            LibraryLocation(root, crumbs)
        }.getOrNull()
    }

    private fun encodeLocation(location: LibraryLocation): String {
        val crumbs = JSONArray()
        location.crumbs.forEach { crumb ->
            crumbs.put(
                JSONObject()
                    .put("docId", crumb.docId)
                    .put("name", crumb.name)
                    .put("path", crumb.relativePath),
            )
        }
        return JSONObject()
            .put("root", location.rootUri)
            .put("crumbs", crumbs)
            .toString()
    }

    private fun decodeProgress(raw: String?): Map<String, ReadingProgress> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            val result = LinkedHashMap<String, ReadingProgress>(json.length())
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val item = json.optJSONObject(key) ?: continue
                result[key] = ReadingProgress(
                    page = item.optInt("page", 0).coerceAtLeast(0),
                    total = item.optInt("total", 0).coerceAtLeast(0),
                    updatedAt = item.optLong("updatedAt", 0L),
                    title = item.optString("title", ""),
                    docId = item.optString("docId", ""),
                    rootUri = item.optString("rootUri", ""),
                )
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeProgress(map: Map<String, ReadingProgress>): String {
        val json = JSONObject()
        map.forEach { (key, value) ->
            val item = JSONObject()
            item.put("page", value.page)
            item.put("total", value.total)
            item.put("updatedAt", value.updatedAt)
            item.put("title", value.title)
            item.put("docId", value.docId)
            item.put("rootUri", value.rootUri)
            json.put(key, item)
        }
        return json.toString()
    }

    private companion object {
        const val MAX_PROGRESS_ENTRIES = 500
    }
}
