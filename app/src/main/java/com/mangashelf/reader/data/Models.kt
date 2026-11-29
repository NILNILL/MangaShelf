package com.mangashelf.reader.data

import android.net.Uri

/** A single entry returned by a SAF directory query. */
data class DocNode(
    val docId: String,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val uri: Uri,
)

/** One navigable position inside the picked tree. */
data class Crumb(
    val docId: String,
    val name: String,
    val relativePath: String,
)

/** An added library folder (SAF tree). Several of these can be registered at once. */
data class RootFolder(
    val uri: Uri,
    val name: String,
) {
    val key: String get() = uri.toString()
}

/** A PDF sitting in a folder; each file is one chapter ("话"). */
data class PdfFile(
    val docId: String,
    val name: String,
    val uri: Uri,
    val size: Long,
    /** 0 means "not counted yet"; filled in on a background pass. */
    val pageCount: Int = 0,
) {
    val title: String get() = name.substringBeforeLast('.').ifBlank { name }
}

/** A novel file (epub/txt) sitting in a folder; each file is one chapter. */
data class NovelFile(
    val docId: String,
    val name: String,
    val uri: Uri,
    val size: Long,
) {
    val title: String get() = name.substringBeforeLast('.').ifBlank { name }
}

/** A folder that can be browsed into and/or read directly. */
data class MangaFolder(
    val docId: String,
    val name: String,
    val relativePath: String,
    val imageCount: Int,
    val subfolderCount: Int,
    val thumbnail: Uri?,
    val pdfCount: Int = 0,
    val archiveCount: Int = 0,
    val novelCount: Int = 0,
) {
    val hasImages: Boolean get() = imageCount > 0
    val isReadable: Boolean get() = imageCount > 0 || pdfCount > 0 || novelCount > 0
}

/** A comic archive sitting in a folder, waiting to be extracted. */
data class ArchiveFile(
    val docId: String,
    val name: String,
    val uri: Uri,
    val size: Long,
    val kind: ArchiveKind,
) {
    val baseName: String
        get() = name.substringBeforeLast('.').ifBlank { name }
}

enum class ArchiveKind(val label: String) {
    ZIP("ZIP"),
    RAR("RAR"),
    SEVEN_ZIP("7Z"),
    ;

    companion object {
        private val ZIP_EXT = setOf("zip", "cbz")
        private val RAR_EXT = setOf("rar", "cbr")
        private val SEVEN_ZIP_EXT = setOf("7z")

        fun fromFileName(name: String): ArchiveKind? {
            val ext = name.substringAfterLast('.', "").lowercase()
            return when (ext) {
                in ZIP_EXT -> ZIP
                in RAR_EXT -> RAR
                in SEVEN_ZIP_EXT -> SEVEN_ZIP
                else -> null
            }
        }
    }
}

data class DirectoryListing(
    val crumb: Crumb,
    val folders: List<MangaFolder>,
    val pageCount: Int,
    val thumbnail: Uri?,
    val pdfCount: Int = 0,
    val archives: List<ArchiveFile> = emptyList(),
    val pdfFiles: List<PdfFile> = emptyList(),
    val novelFiles: List<NovelFile> = emptyList(),
    val novelCount: Int = 0,
    /** Whether this folder already contains the gallery-hiding `.nomedia` marker. */
    val hasNomedia: Boolean = false,
)

enum class PageKind { IMAGE, PDF }

data class Page(
    val uri: Uri,
    val name: String,
    val kind: PageKind = PageKind.IMAGE,
    val pdfPage: Int = 0,
) {
    /** Stable identity for zoom state, list keys and the render cache. */
    val key: String get() = if (kind == PageKind.PDF) "$uri#p$pdfPage" else uri.toString()
}

data class Chapter(
    val docId: String,
    val name: String,
    val relativePath: String,
    val pages: List<Page>,
    val rootKey: String = "",
    /** Name of the manga folder this chapter belongs to, shown in the reader chrome. */
    val bookName: String = "",
)

data class ReadingProgress(
    val page: Int,
    val total: Int,
    val updatedAt: Long,
    val title: String,
    val docId: String,
    val rootUri: String = "",
)

enum class ChapterType { FOLDER, PDF, NOVEL }

/** A chapter in the reading order, used by the previous/next buttons and the chapter sheet. */
data class ChapterRef(
    val rootKey: String,
    val docId: String,
    val name: String,
    val path: String,
    val type: ChapterType = ChapterType.FOLDER,
    val bookName: String = "",
    /** Source PDF for [ChapterType.PDF]; null for folders. */
    val uri: Uri? = null,
)

data class ReaderSession(
    val chapter: Chapter,
    val startPage: Int,
    val prevChapter: ChapterRef? = null,
    val nextChapter: ChapterRef? = null,
    /** Manga folder name; empty for plain image folders. */
    val bookName: String = "",
    /** All chapters of the book, in reading order, for the chapter sheet. */
    val chapters: List<ChapterRef> = emptyList(),
    val chapterIndex: Int = 0,
)

/** One renderable piece of a novel chapter: text (with heading flag) or an image. */
sealed interface NovelBlock {
    data class Text(val text: String, val heading: Boolean = false) : NovelBlock
    data class Image(val path: String) : NovelBlock
}

/** Reading background for novels; a global setting. */
enum class NovelTheme(val key: String, val label: String) {
    PAPER("paper", "米白"),
    GREEN("green", "护眼绿"),
    YELLOW("yellow", "羊皮纸"),
    DARK("dark", "夜间"),
    ;

    companion object {
        fun fromKey(key: String?): NovelTheme = entries.firstOrNull { it.key == key } ?: PAPER
    }
}

/** Whole-app color theme, chosen in Settings. */
enum class AppTheme(val key: String, val label: String) {
    DARK("dark", "深色"),
    PAPER("paper", "米白"),
    GREEN("green", "护眼绿"),
    YELLOW("yellow", "羊皮纸"),
    ;

    companion object {
        fun fromKey(key: String?): AppTheme = entries.firstOrNull { it.key == key } ?: DARK
    }
}

/** Text reader state for epub/txt chapters. */
data class NovelSession(
    val chapter: ChapterRef,
    val blocks: List<NovelBlock>,
    val startBlock: Int,
    val prevChapter: ChapterRef? = null,
    val nextChapter: ChapterRef? = null,
    val chapters: List<ChapterRef> = emptyList(),
    val chapterIndex: Int = 0,
)

/** Book list restored when the app reopens. */
data class LibraryLocation(
    val rootUri: String,
    val crumbs: List<Crumb>,
)

/** Chapters of one library folder, used by the merged "all chapters" view. */
data class FlatSection(
    val root: RootFolder,
    val folders: List<MangaFolder>,
)

/** Remembered scroll offset of the book grid / chapter list. */
data class ScrollPos(
    val index: Int,
    val offset: Int,
)

/** Progress of the "extract archives" job shown in a dialog. */
data class ExtractionState(
    val total: Int,
    val index: Int,
    val archiveName: String,
    val detail: String = "",
    val finished: Boolean = false,
    val message: String? = null,
)

enum class ReaderMode(val key: String) {
    PAGED("paged"),
    WEBTOON("webtoon"),
    ;

    companion object {
        fun fromKey(key: String?): ReaderMode = entries.firstOrNull { it.key == key } ?: PAGED
    }
}

enum class SortMode(val key: String) {
    NAME("name"),
    PAGES("pages"),
    RECENT("recent"),
    ;

    companion object {
        fun fromKey(key: String?): SortMode = entries.firstOrNull { it.key == key } ?: NAME
    }
}
