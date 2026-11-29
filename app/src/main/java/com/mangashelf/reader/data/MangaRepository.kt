package com.mangashelf.reader.data

import android.content.Context
import android.net.Uri
import com.mangashelf.reader.util.sortedNaturally
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class MangaRepository(private val context: Context) {

    private val saf = SafSource(context)

    companion object {
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
        private const val MAX_FLAT_DEPTH = 10
        private const val MAX_FLAT_ENTRIES = 3000

        fun isImageName(name: String?): Boolean {
            val n = name ?: return false
            val ext = n.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return ext in IMAGE_EXTENSIONS
        }

        fun isPdfName(name: String?): Boolean {
            val n = name ?: return false
            return n.substringAfterLast('.', "").lowercase(Locale.ROOT) == "pdf"
        }

        fun isNovelName(name: String?): Boolean {
            val n = name ?: return false
            val ext = n.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return ext == "epub" || ext == "txt"
        }

        /**
         * File names that act as a folder cover instead of a page. Only the exact
         * stem counts, so a page like "icon_01.jpg" is still read normally.
         */
        private val COVER_STEMS = setOf("icon", "cover", "封面", "folder", "poster")

        fun isCoverName(name: String?): Boolean {
            val n = name ?: return false
            if (!isImageName(n)) return false
            val stem = n.substringBeforeLast('.', n).trim().lowercase(Locale.ROOT)
            return stem in COVER_STEMS
        }

        /** Splits image nodes into (cover, pages) without any extra directory query. */
        fun splitCover(nodes: List<DocNode>): Pair<DocNode?, List<DocNode>> {
            val cover = nodes.firstOrNull { isCoverName(it.name) }
            val pages = if (cover == null) nodes else nodes.filter { it.docId != cover.docId }
            return cover to pages
        }

        /** "primary:Comics/One Piece" -> "One Piece" */
        private fun displayNameFromDocId(docId: String): String {
            val withoutVolume = docId.substringAfter(':', docId)
            val last = withoutVolume.substringAfterLast('/')
            return last.ifBlank { docId.ifBlank { "漫画库" } }
        }
    }

    fun rootCrumb(treeUri: Uri): Crumb {
        val docId = saf.treeDocumentId(treeUri)
        return Crumb(docId = docId, name = displayNameFromDocId(docId), relativePath = "")
    }

    suspend fun listing(treeUri: Uri, crumb: Crumb): DirectoryListing = withContext(Dispatchers.IO) {
        val children = saf.children(treeUri, crumb.docId)
        val images = children
            .filter { !it.isDir && isImageName(it.name) }
            .sortedNaturally { it.name }
        val (cover, pages) = splitCover(images)
        val pdfs = children
            .filter { !it.isDir && isPdfName(it.name) }
            .sortedNaturally { it.name }
            .map { node ->
                PdfFile(
                    docId = node.docId,
                    name = node.name,
                    uri = node.uri,
                    size = node.size,
                )
            }
        val archives = children
            .filter { !it.isDir && ArchiveKind.fromFileName(it.name) != null }
            .sortedNaturally { it.name }
            .map { node ->
                ArchiveFile(
                    docId = node.docId,
                    name = node.name,
                    uri = node.uri,
                    size = node.size,
                    kind = ArchiveKind.fromFileName(node.name) ?: ArchiveKind.ZIP,
                )
            }
        val novels = children
            .filter { !it.isDir && isNovelName(it.name) }
            .sortedNaturally { it.name }
            .map { node ->
                NovelFile(
                    docId = node.docId,
                    name = node.name,
                    uri = node.uri,
                    size = node.size,
                )
            }
        val folders = children
            .filter { it.isDir }
            .sortedNaturally { it.name }
            .map { describe(treeUri, it, childPath(crumb.relativePath, it.name)) }
        DirectoryListing(
            crumb = crumb,
            folders = folders,
            pageCount = pages.size,
            thumbnail = cover?.uri ?: pages.firstOrNull()?.uri,
            pdfCount = pdfs.size,
            archives = archives,
            pdfFiles = pdfs,
            novelFiles = novels,
            novelCount = novels.size,
            hasNomedia = children.any { !it.isDir && it.name.equals(".nomedia", ignoreCase = true) },
        )
    }

    suspend fun chapter(treeUri: Uri, docId: String, name: String, relativePath: String): Chapter =
        withContext(Dispatchers.IO) {
            val images = saf.children(treeUri, docId)
                .filter { !it.isDir && isImageName(it.name) }
                .sortedNaturally { it.name }
            val (_, pagesWithoutCover) = splitCover(images)
            val pages = pagesWithoutCover
                .map { Page(uri = it.uri, name = it.name, kind = PageKind.IMAGE) }

            Chapter(
                docId = docId,
                name = name,
                relativePath = relativePath,
                pages = pages,
                rootKey = treeUri.toString(),
            )
        }

    /** One PDF file = one chapter ("话"). */
    suspend fun pdfChapter(
        treeUri: Uri,
        pdfUri: Uri,
        docId: String,
        title: String,
        bookName: String,
        chapterPath: String,
    ): Chapter = withContext(Dispatchers.IO) {
        val count = PdfPageRenderer.get(context).pageCount(pdfUri)
        val pages = (0 until count).map { index ->
            Page(
                uri = pdfUri,
                name = "$title · 第 ${index + 1} 页",
                kind = PageKind.PDF,
                pdfPage = index,
            )
        }
        Chapter(
            docId = docId,
            name = title,
            relativePath = chapterPath,
            pages = pages,
            rootKey = treeUri.toString(),
            bookName = bookName,
        )
    }

    /** Every folder below [root] that directly holds images, i.e. the "final" chapter folders. */
    suspend fun flatChapters(treeUri: Uri, root: Crumb): List<MangaFolder> = withContext(Dispatchers.IO) {
        val out = ArrayList<MangaFolder>()
        walk(treeUri, root.docId, root.name, "", 0, out)
        out
    }

    private fun describe(treeUri: Uri, dir: DocNode, path: String): MangaFolder {
        val children = saf.children(treeUri, dir.docId)
        val images = children.filter { !it.isDir && isImageName(it.name) }.sortedNaturally { it.name }
        val (cover, pages) = splitCover(images)
        return MangaFolder(
            docId = dir.docId,
            name = dir.name,
            relativePath = path,
            imageCount = pages.size,
            subfolderCount = children.count { it.isDir },
            thumbnail = cover?.uri ?: pages.firstOrNull()?.uri,
            pdfCount = children.count { !it.isDir && isPdfName(it.name) },
            archiveCount = children.count { !it.isDir && ArchiveKind.fromFileName(it.name) != null },
            novelCount = children.count { !it.isDir && isNovelName(it.name) },
        )
    }

    private fun walk(
        treeUri: Uri,
        docId: String,
        name: String,
        path: String,
        depth: Int,
        out: MutableList<MangaFolder>,
    ) {
        if (depth > MAX_FLAT_DEPTH || out.size >= MAX_FLAT_ENTRIES) return
        val children = saf.children(treeUri, docId)
        val images = children.filter { !it.isDir && isImageName(it.name) }.sortedNaturally { it.name }
        val (cover, pages) = splitCover(images)
        val pdfs = children.filter { !it.isDir && isPdfName(it.name) }
        val novels = children.filter { !it.isDir && isNovelName(it.name) }
        val dirs = children.filter { it.isDir }.sortedNaturally { it.name }
        if (pages.isNotEmpty() || pdfs.isNotEmpty() || novels.isNotEmpty()) {
            out += MangaFolder(
                docId = docId,
                name = name,
                relativePath = path,
                imageCount = pages.size,
                subfolderCount = dirs.size,
                thumbnail = cover?.uri ?: pages.firstOrNull()?.uri,
                pdfCount = pdfs.size,
                archiveCount = children.count { !it.isDir && ArchiveKind.fromFileName(it.name) != null },
                novelCount = novels.size,
            )
        }
        dirs.forEach { child ->
            walk(
                treeUri = treeUri,
                docId = child.docId,
                name = child.name,
                path = childPath(path, child.name),
                depth = depth + 1,
                out = out,
            )
        }
    }

    private fun childPath(parent: String, child: String): String =
        if (parent.isEmpty()) child else "$parent/$child"
}
