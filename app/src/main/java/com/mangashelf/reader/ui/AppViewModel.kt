package com.mangashelf.reader.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mangashelf.reader.BuildConfig
import com.mangashelf.reader.data.ArchiveExtractor
import com.mangashelf.reader.data.ArchiveFile
import com.mangashelf.reader.data.AppTheme
import com.mangashelf.reader.data.Chapter
import com.mangashelf.reader.data.ChapterRef
import com.mangashelf.reader.data.ChapterType
import com.mangashelf.reader.data.Crumb
import com.mangashelf.reader.data.DirectoryListing
import com.mangashelf.reader.data.ExtractionState
import com.mangashelf.reader.data.FlatSection
import com.mangashelf.reader.data.LibraryCache
import com.mangashelf.reader.data.LibraryLocation
import com.mangashelf.reader.data.MangaFolder
import com.mangashelf.reader.data.MangaRepository
import com.mangashelf.reader.data.NovelFile
import com.mangashelf.reader.data.NovelLoader
import com.mangashelf.reader.data.NovelSession
import com.mangashelf.reader.data.NovelTheme
import com.mangashelf.reader.data.PdfFile
import com.mangashelf.reader.data.PdfPageRenderer
import com.mangashelf.reader.data.Prefs
import com.mangashelf.reader.data.ReaderMode
import com.mangashelf.reader.data.ReaderSession
import com.mangashelf.reader.data.ReadingProgress
import com.mangashelf.reader.data.RootFolder
import com.mangashelf.reader.data.SafWriter
import com.mangashelf.reader.data.ScrollPos
import com.mangashelf.reader.data.SortMode
import com.mangashelf.reader.data.UpdateChecker
import com.mangashelf.reader.data.UpdateInfo
import com.mangashelf.reader.data.UpdateResult
import com.mangashelf.reader.util.NaturalOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Reading progress is keyed per library folder so several roots can coexist. */
fun progressKey(rootKey: String, path: String): String = "$rootKey|$path"

fun progressFor(
    progress: Map<String, ReadingProgress>,
    rootKey: String,
    path: String,
): ReadingProgress? = progress[progressKey(rootKey, path)] ?: progress[path]

/**
 * Most recently read chapter of a PDF book, matched by document id so it still
 * works after the folder is re-scanned or the app is restarted.
 */
fun latestProgressFor(
    pdfDocIds: Collection<String>,
    progress: Map<String, ReadingProgress>,
): ReadingProgress? {
    if (pdfDocIds.isEmpty()) return null
    val ids = pdfDocIds.toHashSet()
    return progress.values.filter { it.docId in ids }.maxByOrNull { it.updatedAt }
}

data class LibraryUiState(
    val roots: List<RootFolder> = emptyList(),
    val currentRoot: RootFolder? = null,
    val crumbs: List<Crumb> = emptyList(),
    val listing: DirectoryListing? = null,
    val loading: Boolean = false,
    val flat: List<FlatSection>? = null,
    val flatLoading: Boolean = false,
    val progress: Map<String, ReadingProgress> = emptyMap(),
    val sortMode: SortMode = SortMode.NAME,
    val readerMode: ReaderMode = ReaderMode.PAGED,
    val nightDim: Float = 0f,
    val reader: ReaderSession? = null,
    val readerLoading: Boolean = false,
    val novel: NovelSession? = null,
    val novelLoading: Boolean = false,
    val novelTheme: NovelTheme = NovelTheme.PAPER,
    val appTheme: AppTheme = AppTheme.DARK,
    val autoNomedia: Boolean = true,
    val updateInfo: UpdateInfo? = null,
    val updateChecking: Boolean = false,
    val skippedVersion: String = "",
    val infoMessage: String? = null,
    val extraction: ExtractionState? = null,
    val needsPicker: Boolean = false,
    val error: String? = null,
) {
    val currentCrumb: Crumb? get() = crumbs.lastOrNull()

    val latestProgress: ReadingProgress?
        get() = progress.values.maxByOrNull { it.updatedAt }
}

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = MangaRepository(application)
    private val prefs = Prefs(application)
    private val resolver = application.contentResolver
    private val cache = LibraryCache(application, viewModelScope)
    private val archiveExtractor = ArchiveExtractor(application)
    private val safWriter = SafWriter(application)
    private val novelLoader = NovelLoader(application)

    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var flatJob: Job? = null
    private var extractionJob: Job? = null
    private var pdfCountJob: Job? = null
    private val lastSavedPage = HashMap<String, Int>()
    private val scrollPositions = HashMap<String, ScrollPos>()

    private var chapterQueue: List<ChapterRef> = emptyList()
    private var chapterIndex: Int = -1

    init {
        collectPreferences()
        viewModelScope.launch {
            cache.restore()
            restoreLibrary()
        }
        if (BuildConfig.ONLINE) {
            viewModelScope.launch { checkForUpdates(manual = false) }
        }
    }

    private fun collectPreferences() {
        viewModelScope.launch {
            prefs.readerMode.collect { mode -> _state.update { it.copy(readerMode = mode) } }
        }
        viewModelScope.launch {
            prefs.nightDim.collect { dim -> _state.update { it.copy(nightDim = dim) } }
        }
        viewModelScope.launch {
            prefs.novelTheme.collect { theme -> _state.update { it.copy(novelTheme = theme) } }
        }
        viewModelScope.launch {
            prefs.appTheme.collect { theme -> _state.update { it.copy(appTheme = theme) } }
        }
        viewModelScope.launch {
            prefs.autoNomedia.collect { enabled -> _state.update { it.copy(autoNomedia = enabled) } }
        }
        viewModelScope.launch {
            prefs.skippedVersion.collect { version -> _state.update { it.copy(skippedVersion = version) } }
        }
        viewModelScope.launch {
            prefs.progress.collect { map -> _state.update { it.copy(progress = map) } }
        }
        viewModelScope.launch {
            prefs.sortMode.collect { mode ->
                if (_state.value.sortMode != mode) {
                    _state.update { current -> applySort(current.copy(sortMode = mode), mode) }
                }
            }
        }
    }

    // ------------------------------------------------------------- restoring

    private suspend fun restoreLibrary() {
        var roots = prefs.roots.first()

        // v1.0.0 → v1.1.0: one remembered tree uri becomes the first library folder.
        val legacy = prefs.legacyTreeUri()
        if (legacy != null) {
            if (hasPermission(legacy) && roots.none { it.key == legacy.toString() }) {
                roots = roots + RootFolder(legacy, repo.rootCrumb(legacy).name)
                prefs.setRoots(roots)
            }
            prefs.clearLegacyTreeUri()
        }

        val permitted = roots.filter { hasPermission(it.uri) }
        if (permitted.size != roots.size) {
            roots = permitted
            prefs.setRoots(roots)
        }

        if (roots.isEmpty()) {
            _state.update { it.copy(roots = emptyList(), needsPicker = true) }
            return
        }

        val sortMode = prefs.sortMode.first()
        val stored = prefs.location.first()
        val storedRoot = stored?.let { location -> roots.firstOrNull { it.key == location.rootUri } }
        val root = storedRoot ?: roots.first()
        val rootCrumb = repo.rootCrumb(root.uri)
        val crumbs = stored?.crumbs
            ?.takeIf { it.isNotEmpty() && it.first().docId == rootCrumb.docId }
            ?: listOf(rootCrumb)

        prefs.setCurrentRoot(root.uri)
        _state.update {
            it.copy(
                roots = roots,
                currentRoot = root,
                crumbs = crumbs,
                sortMode = sortMode,
                needsPicker = false,
            )
        }
        loadListing()
        persistLocation()
    }

    private fun hasPermission(uri: Uri): Boolean = resolver.persistedUriPermissions.any {
        it.isReadPermission && it.uri.toString() == uri.toString()
    }

    private fun hasWritePermission(uri: Uri): Boolean = resolver.persistedUriPermissions.any {
        it.isWritePermission && it.uri.toString() == uri.toString()
    }

    // ---------------------------------------------------------- library roots

    fun onFolderPicked(uri: Uri) {
        viewModelScope.launch {
            // Ask for write access too: extraction needs to create files. Providers
            // that only grant read still work for browsing.
            val granted = runCatching {
                resolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }.isSuccess || runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess

            if (!granted) {
                _state.update { it.copy(error = "没有拿到文件夹权限，请重新选择") }
                return@launch
            }

            val roots = prefs.roots.first()
            val existing = roots.firstOrNull { it.key == uri.toString() }
            if (existing != null) {
                switchRoot(existing)
                return@launch
            }
            val root = RootFolder(uri, repo.rootCrumb(uri).name)
            val newRoots = roots + root
            prefs.setRoots(newRoots)
            prefs.setCurrentRoot(uri)
            _state.update {
                it.copy(
                    roots = newRoots,
                    currentRoot = root,
                    crumbs = listOf(repo.rootCrumb(uri)),
                    listing = null,
                    flat = null,
                    needsPicker = false,
                    error = null,
                )
            }
            persistLocation()
            // A newly added folder is read once, right away.
            loadListing(force = true)
        }
    }

    fun switchRoot(root: RootFolder) {
        viewModelScope.launch { prefs.setCurrentRoot(root.uri) }
        _state.update {
            it.copy(
                currentRoot = root,
                crumbs = listOf(repo.rootCrumb(root.uri)),
                listing = null,
                flat = null,
                error = null,
            )
        }
        persistLocation()
        loadListing()
    }

    fun removeRoot(root: RootFolder) {
        viewModelScope.launch {
            val roots = prefs.roots.first().filterNot { it.key == root.key }
            prefs.setRoots(roots)
            cache.removeRoot(root.key)
            if (roots.isEmpty()) {
                prefs.setCurrentRoot(null)
                _state.update {
                    it.copy(
                        roots = emptyList(),
                        currentRoot = null,
                        crumbs = emptyList(),
                        listing = null,
                        flat = null,
                        needsPicker = true,
                    )
                }
                return@launch
            }
            _state.update { it.copy(roots = roots, flat = null) }
            if (_state.value.currentRoot?.key == root.key) {
                switchRoot(roots.first())
            }
        }
    }

    fun markPickerShown() {
        _state.update { it.copy(needsPicker = false) }
    }

    // ------------------------------------------------------------- browsing

    fun onFolderClicked(folder: MangaFolder) {
        when {
            // A folder holding PDFs is a "book": enter it to pick a chapter ("话").
            folder.pdfCount > 0 -> enterFolder(folder)
            folder.imageCount > 0 && folder.subfolderCount == 0 -> openChapter(folder)
            else -> enterFolder(folder)
        }
    }

    fun enterFolder(folder: MangaFolder) {
        _state.update {
            it.copy(
                crumbs = it.crumbs + Crumb(folder.docId, folder.name, folder.relativePath),
                listing = null,
                flat = null,
                error = null,
            )
        }
        persistLocation()
        loadListing()
    }

    fun navigateToCrumb(index: Int) {
        val current = _state.value
        if (index < 0 || index >= current.crumbs.size) return
        if (index == current.crumbs.lastIndex) return
        _state.update {
            it.copy(crumbs = it.crumbs.take(index + 1), listing = null, flat = null, error = null)
        }
        persistLocation()
        loadListing()
    }

    fun navigateUp(): Boolean {
        val current = _state.value
        if (current.flat != null) {
            _state.update { it.copy(flat = null) }
            return true
        }
        if (current.crumbs.size <= 1) return false
        navigateToCrumb(current.crumbs.size - 2)
        return true
    }

    /** Explicit, user triggered re-scan of the current folder (and its chapter cache). */
    fun refresh() {
        val root = _state.value.currentRoot ?: return
        cache.removeRoot(root.key)
        // Clear the current listing so the loading state is actually visible.
        _state.update { it.copy(flat = null, listing = null) }
        loadListing(force = true)
    }

    fun toggleFlatMode() {
        val current = _state.value
        if (current.flat != null) {
            _state.update { it.copy(flat = null) }
            return
        }
        if (current.roots.isEmpty()) return
        flatJob?.cancel()
        flatJob = viewModelScope.launch {
            _state.update { it.copy(flatLoading = true, error = null) }
            try {
                val sections = ArrayList<FlatSection>()
                for (root in _state.value.roots) {
                    val key = "${LibraryCache.PREFIX_FLAT}|${root.key}"
                    val folders = cache.flat(key) ?: run {
                        val scanned = repo.flatChapters(root.uri, repo.rootCrumb(root.uri))
                        cache.putFlat(key, scanned)
                        scanned
                    }
                    sections += FlatSection(root, sortFolders(folders, _state.value.sortMode, root, _state.value.progress))
                }
                _state.update { it.copy(flatLoading = false, flat = sections) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(flatLoading = false, error = e.message ?: "扫描章节失败") }
            }
        }
    }

    private fun loadListing(force: Boolean = false) {
        val snapshot = _state.value
        val root = snapshot.currentRoot ?: return
        val crumb = snapshot.currentCrumb ?: return
        val key = "${LibraryCache.PREFIX_LISTING}|${root.key}|${crumb.docId}"

        // Cancel any scan that belongs to a folder we already navigated away from.
        loadJob?.cancel()

        if (!force) {
            val cached = cache.listing(key)
            // A cache written by 1.2.0 knows the PDF count but not the file list;
            // re-scan once so the chapter rows show up.
            val cacheMissingPdfFiles = cached != null && cached.pdfCount > 0 && cached.pdfFiles.isEmpty()
            if (cached != null && !cacheMissingPdfFiles) {
                _state.update { it.copy(loading = false, listing = sortListing(cached, it)) }
                fillPdfPageCounts(key, crumb, cached)
                maybeAutoNomedia(key, root, crumb, cached)
                return
            }
        }

        loadJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val listing = repo.listing(root.uri, crumb)
                cache.putListing(key, listing)
                if (_state.value.currentCrumb?.docId != crumb.docId) return@launch
                _state.update { it.copy(loading = false, listing = sortListing(listing, it)) }
                fillPdfPageCounts(key, crumb, listing)
                maybeAutoNomedia(key, root, crumb, listing)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value.currentCrumb?.docId != crumb.docId) return@launch
                _state.update { it.copy(loading = false, error = e.message ?: "读取文件夹失败") }
            }
        }
    }

    /**
     * Counting PDF pages means opening every file, so it happens in the
     * background after the folder is already on screen.
     */
    private fun fillPdfPageCounts(key: String, crumb: Crumb, listing: DirectoryListing) {
        if (listing.pdfFiles.isEmpty() || listing.pdfFiles.all { it.pageCount > 0 }) return
        pdfCountJob?.cancel()
        pdfCountJob = viewModelScope.launch {
            val renderer = PdfPageRenderer.get(getApplication())
            val filled = withContext(Dispatchers.IO) {
                listing.pdfFiles.map { pdf ->
                    if (pdf.pageCount > 0) pdf else pdf.copy(pageCount = renderer.pageCount(pdf.uri))
                }
            }
            if (filled.any { it.pageCount > 0 }) {
                cache.putListing(key, listing.copy(pdfFiles = filled))
                if (_state.value.currentCrumb?.docId == crumb.docId) {
                    _state.update { state ->
                        state.copy(listing = state.listing?.copy(pdfFiles = filled))
                    }
                }
            }
        }
    }

    /**
     * Optional: drop a `.nomedia` into comic folders so the phone gallery
     * (especially MIUI) does not index the pages. Needs write permission.
     */
    private fun maybeAutoNomedia(key: String, root: RootFolder, crumb: Crumb, listing: DirectoryListing) {
        if (!_state.value.autoNomedia) return
        if (listing.hasNomedia) return
        if (listing.pageCount <= 0 && listing.thumbnail == null) return
        if (!hasWritePermission(root.uri)) return
        viewModelScope.launch {
            val added = runCatching { safWriter.ensureNomedia(root.uri, crumb.docId) }.isSuccess
            if (!added) return@launch
            cache.putListing(key, listing.copy(hasNomedia = true))
            if (_state.value.currentCrumb?.docId == crumb.docId) {
                _state.update { state ->
                    state.copy(listing = state.listing?.copy(hasNomedia = true))
                }
            }
        }
    }

    private fun persistLocation() {
        val snapshot = _state.value
        val root = snapshot.currentRoot ?: return
        viewModelScope.launch {
            prefs.setLocation(LibraryLocation(root.key, snapshot.crumbs))
        }
    }

    // ----------------------------------------------------------------- sorting

    fun setSortMode(mode: SortMode) {
        if (_state.value.sortMode == mode) return
        _state.update { applySort(it.copy(sortMode = mode), mode) }
        viewModelScope.launch { prefs.setSortMode(mode) }
    }

    private fun applySort(state: LibraryUiState, mode: SortMode): LibraryUiState {
        val root = state.currentRoot
        val listing = state.listing?.let { current ->
            if (root == null) current else current.copy(
                folders = sortFolders(current.folders, mode, root, state.progress),
            )
        }
        val flat = state.flat?.map { section ->
            section.copy(folders = sortFolders(section.folders, mode, section.root, state.progress))
        }
        return state.copy(listing = listing, flat = flat)
    }

    private fun sortListing(listing: DirectoryListing, state: LibraryUiState): DirectoryListing {
        val root = state.currentRoot ?: return listing
        return listing.copy(
            folders = sortFolders(listing.folders, state.sortMode, root, state.progress),
        )
    }

    private fun sortFolders(
        folders: List<MangaFolder>,
        mode: SortMode,
        root: RootFolder?,
        progress: Map<String, ReadingProgress>,
    ): List<MangaFolder> {
        val rootKey = root?.key.orEmpty()
        return when (mode) {
            SortMode.NAME -> folders.sortedWith(
                Comparator { a, b -> NaturalOrder.compare(a.name, b.name) },
            )
            SortMode.PAGES -> folders.sortedWith(
                Comparator { a, b ->
                    if (a.imageCount != b.imageCount) {
                        b.imageCount - a.imageCount
                    } else {
                        NaturalOrder.compare(a.name, b.name)
                    }
                },
            )
            SortMode.RECENT -> folders.sortedWith(
                Comparator { a, b ->
                    val pa = progressFor(progress, rootKey, a.relativePath)?.updatedAt ?: 0L
                    val pb = progressFor(progress, rootKey, b.relativePath)?.updatedAt ?: 0L
                    when {
                        pb > pa -> 1
                        pa > pb -> -1
                        else -> NaturalOrder.compare(a.name, b.name)
                    }
                },
            )
        }
    }

    // -------------------------------------------------------------- extraction

    fun startExtraction(archives: List<ArchiveFile>) {
        val snapshot = _state.value
        val root = snapshot.currentRoot ?: return
        val crumb = snapshot.currentCrumb ?: return
        if (archives.isEmpty()) return
        if (!hasWritePermission(root.uri)) {
            _state.update {
                it.copy(error = "没有写入权限。请点「文件夹」→ 重新添加这个文件夹，并在系统提示里允许修改内容。")
            }
            return
        }

        extractionJob?.cancel()
        extractionJob = viewModelScope.launch {
            val workRoot = File(getApplication<Application>().cacheDir, "extract_${System.currentTimeMillis()}")
            var failures = 0
            var lastError: String? = null
            _state.update {
                it.copy(extraction = ExtractionState(total = archives.size, index = 0, archiveName = ""))
            }
            try {
                withContext(Dispatchers.IO) {
                    archives.forEachIndexed { index, archive ->
                        _state.update {
                            it.copy(
                                extraction = ExtractionState(
                                    total = archives.size,
                                    index = index + 1,
                                    archiveName = archive.name,
                                    detail = "准备中…",
                                ),
                            )
                        }
                        try {
                            val outDir = archiveExtractor.extract(
                                uri = archive.uri,
                                fileName = archive.name,
                                kind = archive.kind,
                                workDir = File(workRoot, "a$index"),
                            ) { detail ->
                                _state.update { s -> s.copy(extraction = s.extraction?.copy(detail = detail)) }
                            }
                            val folderName = uniqueFolderName(root.uri, crumb.docId, archive.baseName)
                            val targetDocId = safWriter.ensureDirectory(root.uri, crumb.docId, folderName)
                            // Keep the extracted folder out of the system gallery.
                            safWriter.ensureNomedia(root.uri, targetDocId)
                            copyImagesIntoTree(outDir, root.uri, targetDocId) { copied ->
                                _state.update {
                                    s -> s.copy(extraction = s.extraction?.copy(detail = "已写入 $copied 张图片"))
                                }
                            }
                            outDir.deleteRecursively()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failures++
                            lastError = e.message ?: e.javaClass.simpleName
                        }
                    }
                }
            } finally {
                workRoot.deleteRecursively()
            }

            cache.removeRoot(root.key)
            _state.update {
                it.copy(
                    extraction = ExtractionState(
                        total = archives.size,
                        index = archives.size,
                        archiveName = "",
                        finished = true,
                        message = if (failures == 0) {
                            "解压完成，共 ${archives.size} 个压缩包"
                        } else {
                            "完成，${failures} 个失败：${lastError.orEmpty().take(120)}"
                        },
                    ),
                )
            }
            loadListing(force = true)
        }
    }

    fun cancelExtraction() {
        extractionJob?.cancel()
        extractionJob = null
        // Clear the dialog; whatever was already written stays on disk.
        _state.update { it.copy(extraction = null) }
    }

    fun dismissExtraction() {
        // The extraction job already re-scanned the folder when it finished.
        _state.update { it.copy(extraction = null) }
    }

    private fun copyImagesIntoTree(
        sourceDir: File,
        treeUri: Uri,
        targetDocId: String,
        onCount: (Int) -> Unit,
    ) {
        val dirCache = HashMap<String, String>()
        dirCache[""] = targetDocId
        var copied = 0
        sourceDir.walkTopDown().forEach { file ->
            if (!file.isFile || !MangaRepository.isImageName(file.name)) return@forEach
            val relative = file.relativeTo(sourceDir).path.replace('\\', '/')
            val parentPath = relative.substringBeforeLast('/', "")
            val parentDocId = ensureDirPath(dirCache, treeUri, targetDocId, parentPath)
            val created = safWriter.createFile(
                treeUri,
                parentDocId,
                file.name,
                safWriter.mimeTypeFor(file.name),
            )
            resolver.openOutputStream(created)?.use { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            }
            copied++
            if (copied % 5 == 0) onCount(copied)
        }
        onCount(copied)
    }

    private fun ensureDirPath(
        cache: MutableMap<String, String>,
        treeUri: Uri,
        rootDocId: String,
        relativeDir: String,
    ): String {
        if (relativeDir.isBlank()) return rootDocId
        cache[relativeDir]?.let { return it }
        val parentPath = relativeDir.substringBeforeLast('/', "")
        val name = relativeDir.substringAfterLast('/')
        val parentDocId = ensureDirPath(cache, treeUri, rootDocId, parentPath)
        val docId = safWriter.ensureDirectory(treeUri, parentDocId, name)
        safWriter.ensureNomedia(treeUri, docId)
        cache[relativeDir] = docId
        return docId
    }

    private fun uniqueFolderName(treeUri: Uri, parentDocId: String, base: String): String {
        val safeBase = base.replace('/', '_').replace('\\', '_').trim().ifBlank { "解压结果" }
        var candidate = safeBase
        var counter = 2
        while (safWriter.findChild(treeUri, parentDocId, candidate, directory = true) != null) {
            candidate = "$safeBase ($counter)"
            counter++
            if (counter > 99) break
        }
        return candidate
    }

    // ------------------------------------------------------------------ reader

    fun openChapter(folder: MangaFolder, root: RootFolder? = null) {
        val current = _state.value
        val targetRoot = root ?: current.currentRoot ?: return
        val queue = when {
            current.flat != null -> current.flat.flatMap { section ->
                section.folders.filter { it.imageCount > 0 }.map { readable ->
                    ChapterRef(section.root.key, readable.docId, readable.name, readable.relativePath)
                }
            }
            targetRoot.key == current.currentRoot?.key -> refsOf(current.listing?.folders.orEmpty(), targetRoot)
            else -> emptyList()
        }
        val index = queue.indexOfFirst { it.rootKey == targetRoot.key && it.docId == folder.docId }
        val single = ChapterRef(targetRoot.key, folder.docId, folder.name, folder.relativePath)
        if (index >= 0) {
            launchReader(queue, index)
        } else {
            launchReader(listOf(single), 0)
        }
    }

    fun openCurrentFolder() {
        val current = _state.value
        val root = current.currentRoot ?: return
        val crumb = current.currentCrumb ?: return
        launchReader(listOf(ChapterRef(root.key, crumb.docId, crumb.name, crumb.relativePath)), 0)
    }

    /** Opens one PDF chapter; the whole PDF list of the folder becomes the chapter list. */
    fun openPdf(pdf: PdfFile, files: List<PdfFile>) {
        val current = _state.value
        val root = current.currentRoot ?: return
        val crumb = current.currentCrumb ?: return
        val bookName = crumb.name
        val bookPath = crumb.relativePath
        val queue = files.map { file ->
            ChapterRef(
                rootKey = root.key,
                docId = file.docId,
                name = file.title,
                path = if (bookPath.isBlank()) file.name else "$bookPath/${file.name}",
                type = ChapterType.PDF,
                bookName = bookName,
                uri = file.uri,
            )
        }
        val index = queue.indexOfFirst { it.docId == pdf.docId }
        launchReader(queue, if (index >= 0) index else 0)
    }

    /** Opens one novel chapter; the whole novel list of the folder becomes the chapter list. */
    fun openNovel(file: NovelFile, files: List<NovelFile>) {
        val current = _state.value
        val root = current.currentRoot ?: return
        val crumb = current.currentCrumb ?: return
        val bookName = crumb.name
        val bookPath = crumb.relativePath
        val queue = files.map { item ->
            ChapterRef(
                rootKey = root.key,
                docId = item.docId,
                name = item.title,
                path = if (bookPath.isBlank()) item.name else "$bookPath/${item.name}",
                type = ChapterType.NOVEL,
                bookName = bookName,
                uri = item.uri,
            )
        }
        val index = queue.indexOfFirst { it.docId == file.docId }
        launchReader(queue, if (index >= 0) index else 0)
    }

    /** Entry point used by the book page: decides between comic and novel chapters. */
    fun openBookChapter(ref: ChapterRef) {
        val listing = _state.value.listing ?: return
        when (ref.type) {
            ChapterType.PDF -> {
                val index = listing.pdfFiles.indexOfFirst { it.docId == ref.docId }
                if (index >= 0) openPdf(listing.pdfFiles[index], listing.pdfFiles)
            }
            ChapterType.NOVEL -> {
                val index = listing.novelFiles.indexOfFirst { it.docId == ref.docId }
                if (index >= 0) openNovel(listing.novelFiles[index], listing.novelFiles)
            }
            ChapterType.FOLDER -> Unit
        }
    }

    fun onNovelProgress(chapter: ChapterRef, paragraph: Int, total: Int) {
        val key = progressKey(chapter.rootKey, chapter.path)
        if (lastSavedPage[key] == paragraph) return
        lastSavedPage[key] = paragraph
        viewModelScope.launch {
            prefs.saveProgress(
                key,
                ReadingProgress(
                    page = paragraph,
                    total = total,
                    updatedAt = System.currentTimeMillis(),
                    title = chapter.name,
                    docId = chapter.docId,
                    rootUri = chapter.rootKey,
                ),
            )
        }
    }

    fun closeNovel() {
        _state.update { it.copy(novel = null) }
        chapterQueue = emptyList()
        chapterIndex = -1
    }

    /** Jump from the "all chapters" list into a book folder. */
    fun openBook(folder: MangaFolder, root: RootFolder) {
        viewModelScope.launch { prefs.setCurrentRoot(root.uri) }
        _state.update {
            it.copy(
                currentRoot = root,
                crumbs = listOf(
                    repo.rootCrumb(root.uri),
                    Crumb(folder.docId, folder.name, folder.relativePath),
                ),
                listing = null,
                flat = null,
                error = null,
            )
        }
        persistLocation()
        loadListing()
    }

    fun continueReading(entryKey: String, progress: ReadingProgress) {
        val state = _state.value
        val root = state.roots.firstOrNull { it.key == progress.rootUri } ?: state.currentRoot ?: return
        if (progress.docId.isBlank()) return
        val path = if (entryKey.startsWith("${root.key}|")) entryKey.removePrefix("${root.key}|") else entryKey
        // File based chapters are addressed by their extension; rebuild the document
        // uri from the doc id so the reader can open it directly.
        val lower = path.lowercase()
        val type = when {
            lower.endsWith(".pdf") -> ChapterType.PDF
            lower.endsWith(".epub") || lower.endsWith(".txt") -> ChapterType.NOVEL
            else -> ChapterType.FOLDER
        }
        val ref = if (type == ChapterType.FOLDER) {
            ChapterRef(root.key, progress.docId, progress.title, path)
        } else {
            ChapterRef(
                rootKey = root.key,
                docId = progress.docId,
                name = progress.title,
                path = path,
                type = type,
                bookName = path.substringBeforeLast('/', "").substringAfterLast('/'),
                uri = DocumentsContract.buildDocumentUriUsingTree(root.uri, progress.docId),
            )
        }
        launchReader(listOf(ref), 0)
    }

    fun openPreviousChapter() {
        openChapterAt(chapterIndex - 1)
    }

    fun openNextChapter() {
        openChapterAt(chapterIndex + 1)
    }

    fun openChapterAt(index: Int) {
        if (index !in chapterQueue.indices) return
        chapterIndex = index
        loadChapterAt(index)
    }

    fun closeReader() {
        _state.update { it.copy(reader = null) }
        chapterQueue = emptyList()
        chapterIndex = -1
    }
    fun onPageChanged(chapter: Chapter, page: Int) {
        val key = progressKey(chapter.rootKey, chapter.relativePath)
        if (lastSavedPage[key] == page) return
        lastSavedPage[key] = page
        viewModelScope.launch {
            prefs.saveProgress(
                key,
                ReadingProgress(
                    page = page,
                    total = chapter.pages.size,
                    updatedAt = System.currentTimeMillis(),
                    title = chapter.name,
                    docId = chapter.docId,
                    rootUri = chapter.rootKey,
                ),
            )
        }
    }

    fun setReaderMode(mode: ReaderMode) {
        _state.update { it.copy(readerMode = mode) }
        viewModelScope.launch { prefs.setReaderMode(mode) }
    }

    fun setNightDim(dim: Float) {
        _state.update { it.copy(nightDim = dim) }
        viewModelScope.launch { prefs.setNightDim(dim) }
    }

    fun setNovelTheme(theme: NovelTheme) {
        _state.update { it.copy(novelTheme = theme) }
        viewModelScope.launch { prefs.setNovelTheme(theme) }
    }

    fun setAppTheme(theme: AppTheme) {
        _state.update { it.copy(appTheme = theme) }
        viewModelScope.launch { prefs.setAppTheme(theme) }
    }

    fun setAutoNomedia(enabled: Boolean) {
        _state.update { it.copy(autoNomedia = enabled) }
        viewModelScope.launch { prefs.setAutoNomedia(enabled) }
    }

    // ------------------------------------------------------------ update check

    fun checkForUpdates(manual: Boolean = true) {
        if (!BuildConfig.ONLINE) return
        if (_state.value.updateChecking) return
        viewModelScope.launch {
            _state.update { it.copy(updateChecking = true, infoMessage = null) }
            when (val result = UpdateChecker.check(BuildConfig.UPDATE_API, BuildConfig.VERSION_NAME)) {
                is UpdateResult.Success -> {
                    val info = result.info
                    val skipped = _state.value.skippedVersion
                    val show = info != null && (manual || info.version != skipped)
                    _state.update {
                        it.copy(
                            updateChecking = false,
                            updateInfo = if (show) info else null,
                            infoMessage = if (info == null && manual) {
                                "已是最新版本（${BuildConfig.VERSION_NAME}）"
                            } else {
                                null
                            },
                        )
                    }
                }
                is UpdateResult.Failure -> {
                    _state.update {
                        it.copy(
                            updateChecking = false,
                            updateInfo = null,
                            // Only surface failures for manual checks; auto checks stay quiet.
                            infoMessage = if (manual) "检查更新失败：${result.message}" else null,
                        )
                    }
                }
            }
        }
    }

    fun dismissUpdate() {
        _state.update { it.copy(updateInfo = null) }
    }

    /** Remember a skipped version; a newer release will prompt again. */
    fun skipUpdate(version: String) {
        viewModelScope.launch { prefs.setSkippedVersion(version) }
        _state.update { it.copy(updateInfo = null) }
    }

    fun clearSkippedVersion() {
        viewModelScope.launch { prefs.setSkippedVersion("") }
        _state.update { it.copy(skippedVersion = "") }
    }

    fun clearInfoMessage() {
        _state.update { it.copy(infoMessage = null) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    // ------------------------------------------------------------------ scroll

    fun saveScroll(key: String, index: Int, offset: Int) {
        scrollPositions[key] = ScrollPos(index, offset)
    }

    fun scrollPosition(key: String): ScrollPos? = scrollPositions[key]

    private fun refsOf(folders: List<MangaFolder>, root: RootFolder): List<ChapterRef> =
        folders.filter { it.imageCount > 0 }.map {
            ChapterRef(root.key, it.docId, it.name, it.relativePath)
        }

    private fun launchReader(queue: List<ChapterRef>, index: Int) {
        chapterQueue = queue
        chapterIndex = index.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
        loadChapterAt(chapterIndex)
    }

    private fun loadChapterAt(index: Int) {
        val ref = chapterQueue.getOrNull(index) ?: return
        val root = _state.value.roots.firstOrNull { it.key == ref.rootKey }
            ?: _state.value.currentRoot
            ?: return
        viewModelScope.launch {
            _state.update { it.copy(readerLoading = true, novelLoading = false, error = null) }
            try {
                if (ref.type == ChapterType.NOVEL) {
                    val novelUri = ref.uri
                        ?: throw IllegalStateException("文件路径丢失，请重新打开这本书")
                    val blocks = novelLoader.load(
                        uri = novelUri,
                        name = ref.path.substringAfterLast('/'),
                        size = 0L,
                    )
                    if (blocks.isEmpty()) {
                        _state.update {
                            it.copy(readerLoading = false, error = "这个文件里没有可显示的内容")
                        }
                        return@launch
                    }
                    val savedBlock = _state.value.progress[progressKey(ref.rootKey, ref.path)]?.page ?: 0
                    val start = savedBlock.coerceIn(0, blocks.lastIndex)
                    _state.update {
                        it.copy(
                            readerLoading = false,
                            reader = null,
                            novel = NovelSession(
                                chapter = ref,
                                blocks = blocks,
                                startBlock = start,
                                prevChapter = chapterQueue.getOrNull(index - 1),
                                nextChapter = chapterQueue.getOrNull(index + 1),
                                chapters = chapterQueue,
                                chapterIndex = index,
                            ),
                        )
                    }
                    return@launch
                }

                val chapter = when (ref.type) {
                    ChapterType.PDF -> {
                        val pdfUri = ref.uri
                            ?: throw IllegalStateException("PDF 路径丢失，请重新打开这本书")
                        repo.pdfChapter(
                            treeUri = root.uri,
                            pdfUri = pdfUri,
                            docId = ref.docId,
                            title = ref.name,
                            bookName = ref.bookName,
                            chapterPath = ref.path,
                        )
                    }
                    else -> repo.chapter(root.uri, ref.docId, ref.name, ref.path)
                }
                if (chapter.pages.isEmpty()) {
                    _state.update {
                        it.copy(readerLoading = false, error = "这个文件夹里没有可显示的图片或 PDF 页面")
                    }
                    return@launch
                }
                val saved = _state.value.progress[progressKey(chapter.rootKey, chapter.relativePath)]?.page
                    ?: _state.value.progress[chapter.relativePath]?.page
                    ?: 0
                val start = saved.coerceIn(0, chapter.pages.lastIndex)
                _state.update {
                    it.copy(
                        readerLoading = false,
                        novel = null,
                        reader = ReaderSession(
                            chapter = chapter,
                            startPage = start,
                            prevChapter = chapterQueue.getOrNull(index - 1),
                            nextChapter = chapterQueue.getOrNull(index + 1),
                            bookName = ref.bookName,
                            chapters = chapterQueue,
                            chapterIndex = index,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(readerLoading = false, error = "打开失败：${e.message ?: "未知错误"}")
                }
            }
        }
    }
}
