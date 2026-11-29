package com.mangashelf.reader.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Scan results are expensive (one SAF query per child folder), so they are kept
 * in memory *and* on disk. Opening the app, walking back and switching between
 * grid / all-chapters / sort order all reuse this cache instead of re-scanning.
 *
 * The cache is only invalidated by an explicit refresh.
 */
class LibraryCache(context: Context, private val scope: CoroutineScope) {

    private val file = File(context.filesDir, "library_cache.json")
    private val tmpFile = File(context.filesDir, "library_cache.json.tmp")

    private val listings = LinkedHashMap<String, DirectoryListing>()
    private val flats = LinkedHashMap<String, List<MangaFolder>>()
    private var saveJob: Job? = null

    suspend fun restore() = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext
        runCatching {
            val json = JSONObject(file.readText())
            json.optJSONObject(KEY_LISTINGS)?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val item = obj.optJSONObject(key) ?: continue
                    decodeListing(item)?.let { listings[key] = it }
                }
            }
            json.optJSONObject(KEY_FLATS)?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val array = obj.optJSONArray(key) ?: continue
                    flats[key] = decodeFolders(array)
                }
            }
        }
        trim()
    }

    fun listing(key: String): DirectoryListing? {
        val value = listings.remove(key) ?: return null
        listings[key] = value // refresh LRU position
        return value
    }

    fun putListing(key: String, value: DirectoryListing) {
        listings.remove(key)
        listings[key] = value
        trim()
        scheduleSave()
    }

    fun flat(key: String): List<MangaFolder>? {
        val value = flats.remove(key) ?: return null
        flats[key] = value
        return value
    }

    fun putFlat(key: String, value: List<MangaFolder>) {
        flats.remove(key)
        flats[key] = value
        trim()
        scheduleSave()
    }

    /** Drop every cached scan result that belongs to [rootKey]. */
    fun removeRoot(rootKey: String) {
        val listingPrefix = "$PREFIX_LISTING|$rootKey|"
        listings.keys.filter { it.startsWith(listingPrefix) }.forEach { listings.remove(it) }
        flats.remove("$PREFIX_FLAT|$rootKey")
        scheduleSave()
    }

    fun clear() {
        listings.clear()
        flats.clear()
        scheduleSave()
    }

    private fun trim() {
        while (listings.size > MAX_LISTINGS) {
            val oldest = listings.keys.firstOrNull() ?: break
            listings.remove(oldest)
        }
        while (flats.size > MAX_FLATS) {
            val oldest = flats.keys.firstOrNull() ?: break
            flats.remove(oldest)
        }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(500)
            persist()
        }
    }

    private suspend fun persist() = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject()
            val listingJson = JSONObject()
            listings.forEach { (key, value) -> listingJson.put(key, encodeListing(value)) }
            val flatJson = JSONObject()
            flats.forEach { (key, value) -> flatJson.put(key, encodeFolders(value)) }
            root.put(KEY_LISTINGS, listingJson)
            root.put(KEY_FLATS, flatJson)
            tmpFile.writeText(root.toString())
            if (file.exists()) file.delete()
            if (!tmpFile.renameTo(file)) {
                file.writeText(root.toString())
                tmpFile.delete()
            }
        }
    }

    // --------------------------------------------------------------- codecs

    private fun encodeListing(listing: DirectoryListing): JSONObject = JSONObject()
        .put(
            "crumb",
            JSONObject()
                .put("docId", listing.crumb.docId)
                .put("name", listing.crumb.name)
                .put("path", listing.crumb.relativePath),
        )
        .put("folders", encodeFolders(listing.folders))
        .put("pageCount", listing.pageCount)
        .put("thumbnail", listing.thumbnail?.toString() ?: "")
        .put("pdfCount", listing.pdfCount)
        .put("archives", encodeArchives(listing.archives))
        .put("pdfFiles", encodePdfFiles(listing.pdfFiles))
        .put("novelFiles", encodeNovelFiles(listing.novelFiles))
        .put("novelCount", listing.novelCount)
        .put("hasNomedia", listing.hasNomedia)

    private fun decodeListing(json: JSONObject): DirectoryListing? = runCatching {
        val crumb = json.optJSONObject("crumb") ?: return@runCatching null
        DirectoryListing(
            crumb = Crumb(
                docId = crumb.optString("docId"),
                name = crumb.optString("name"),
                relativePath = crumb.optString("path"),
            ),
            folders = decodeFolders(json.optJSONArray("folders") ?: JSONArray()),
            pageCount = json.optInt("pageCount", 0),
            thumbnail = json.optString("thumbnail").takeIf { it.isNotBlank() }?.let(Uri::parse),
            pdfCount = json.optInt("pdfCount", 0),
            archives = decodeArchives(json.optJSONArray("archives") ?: JSONArray()),
            pdfFiles = decodePdfFiles(json.optJSONArray("pdfFiles") ?: JSONArray()),
            novelFiles = decodeNovelFiles(json.optJSONArray("novelFiles") ?: JSONArray()),
            novelCount = json.optInt("novelCount", 0),
            hasNomedia = json.optBoolean("hasNomedia", false),
        )
    }.getOrNull()

    private fun encodeNovelFiles(files: List<NovelFile>): JSONArray {
        val array = JSONArray()
        files.forEach { file ->
            array.put(
                JSONObject()
                    .put("id", file.docId)
                    .put("name", file.name)
                    .put("uri", file.uri.toString())
                    .put("size", file.size),
            )
        }
        return array
    }

    private fun decodeNovelFiles(array: JSONArray): List<NovelFile> = buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val uri = item.optString("uri").takeIf { it.isNotBlank() } ?: continue
            add(
                NovelFile(
                    docId = item.optString("id"),
                    name = item.optString("name"),
                    uri = Uri.parse(uri),
                    size = item.optLong("size", 0L),
                ),
            )
        }
    }

    private fun encodePdfFiles(files: List<PdfFile>): JSONArray {
        val array = JSONArray()
        files.forEach { file ->
            array.put(
                JSONObject()
                    .put("id", file.docId)
                    .put("name", file.name)
                    .put("uri", file.uri.toString())
                    .put("size", file.size)
                    .put("pages", file.pageCount),
            )
        }
        return array
    }

    private fun decodePdfFiles(array: JSONArray): List<PdfFile> = buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val uri = item.optString("uri").takeIf { it.isNotBlank() } ?: continue
            add(
                PdfFile(
                    docId = item.optString("id"),
                    name = item.optString("name"),
                    uri = Uri.parse(uri),
                    size = item.optLong("size", 0L),
                    pageCount = item.optInt("pages", 0),
                ),
            )
        }
    }

    private fun encodeArchives(archives: List<ArchiveFile>): JSONArray {
        val array = JSONArray()
        archives.forEach { archive ->
            array.put(
                JSONObject()
                    .put("id", archive.docId)
                    .put("name", archive.name)
                    .put("uri", archive.uri.toString())
                    .put("size", archive.size)
                    .put("kind", archive.kind.name),
            )
        }
        return array
    }

    private fun decodeArchives(array: JSONArray): List<ArchiveFile> = buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val uri = item.optString("uri").takeIf { it.isNotBlank() } ?: continue
            val kind = runCatching { ArchiveKind.valueOf(item.optString("kind", "ZIP")) }
                .getOrDefault(ArchiveKind.ZIP)
            add(
                ArchiveFile(
                    docId = item.optString("id"),
                    name = item.optString("name"),
                    uri = Uri.parse(uri),
                    size = item.optLong("size", 0L),
                    kind = kind,
                ),
            )
        }
    }

    private fun encodeFolders(folders: List<MangaFolder>): JSONArray {
        val array = JSONArray()
        folders.forEach { folder ->
            array.put(
                JSONObject()
                    .put("id", folder.docId)
                    .put("name", folder.name)
                    .put("path", folder.relativePath)
                    .put("images", folder.imageCount)
                    .put("dirs", folder.subfolderCount)
                    .put("pdfs", folder.pdfCount)
                    .put("archives", folder.archiveCount)
                    .put("novels", folder.novelCount)
                    .put("thumb", folder.thumbnail?.toString() ?: ""),
            )
        }
        return array
    }

    private fun decodeFolders(array: JSONArray): List<MangaFolder> = buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val docId = item.optString("id")
            if (docId.isBlank()) continue
            add(
                MangaFolder(
                    docId = docId,
                    name = item.optString("name"),
                    relativePath = item.optString("path"),
                    imageCount = item.optInt("images", 0),
                    subfolderCount = item.optInt("dirs", 0),
                    thumbnail = item.optString("thumb").takeIf { it.isNotBlank() }?.let(Uri::parse),
                    pdfCount = item.optInt("pdfs", 0),
                    archiveCount = item.optInt("archives", 0),
                    novelCount = item.optInt("novels", 0),
                ),
            )
        }
    }

    companion object {
        const val PREFIX_LISTING = "L"
        const val PREFIX_FLAT = "F"
        private const val KEY_LISTINGS = "listings"
        private const val KEY_FLATS = "flats"
        private const val MAX_LISTINGS = 30
        private const val MAX_FLATS = 4
    }
}
