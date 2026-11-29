package com.mangashelf.reader.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Creates folders/files inside a SAF tree. Used when extracting archives into the
 * folder they were found in.
 */
class SafWriter(private val context: Context) {

    private val resolver get() = context.contentResolver

    /** Returns the document id of [name] inside [parentDocId], creating it if needed. */
    fun ensureDirectory(treeUri: Uri, parentDocId: String, name: String): String {
        findChild(treeUri, parentDocId, name, directory = true)?.let { return it }
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        val created = DocumentsContract.createDocument(
            resolver,
            parentUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            name,
        ) ?: throw IllegalStateException("无法创建文件夹：$name")
        return DocumentsContract.getDocumentId(created)
    }

    fun createFile(treeUri: Uri, parentDocId: String, name: String, mimeType: String): Uri {
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        return DocumentsContract.createDocument(resolver, parentUri, mimeType, name)
            ?: throw IllegalStateException("无法创建文件：$name")
    }

    /**
     * Drops an empty `.nomedia` into the directory so MediaStore (and MIUI's
     * gallery) skip it, keeping extracted comics out of the photo app.
     */
    fun ensureNomedia(treeUri: Uri, parentDocId: String) {
        if (findChild(treeUri, parentDocId, NOMEDIA, directory = false) != null) return
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        runCatching {
            DocumentsContract.createDocument(resolver, parentUri, "application/octet-stream", NOMEDIA)
        }.recoverCatching {
            // Some providers want a matching mime type for the extension-less name.
            DocumentsContract.createDocument(resolver, parentUri, "text/plain", NOMEDIA)
        }
    }

    fun findChild(treeUri: Uri, parentDocId: String, name: String, directory: Boolean): String? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val childName = cursor.getString(1) ?: continue
                if (childName != name) continue
                val mime = cursor.getString(2).orEmpty()
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                if (isDir == directory) return cursor.getString(0)
            }
        }
        return null
    }

    fun mimeTypeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> "application/octet-stream"
    }

    private companion object {
        const val NOMEDIA = ".nomedia"
    }
}
