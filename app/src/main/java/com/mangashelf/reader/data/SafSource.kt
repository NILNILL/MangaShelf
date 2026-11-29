package com.mangashelf.reader.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Thin wrapper around [DocumentsContract] queries.
 *
 * Everything is addressed by (treeUri, documentId) instead of [androidx.documentfile.provider.DocumentFile]
 * because DocumentFile.fromTreeUri(childUri) resolves back to the *root* of the
 * tree, which silently breaks nested browsing.
 */
class SafSource(private val context: Context) {

    fun treeDocumentId(treeUri: Uri): String = DocumentsContract.getTreeDocumentId(treeUri)

    fun documentUri(treeUri: Uri, docId: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

    fun children(treeUri: Uri, parentDocId: String): List<DocNode> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val result = ArrayList<DocNode>()
        val cursor = try {
            context.contentResolver.query(childrenUri, projection, null, null, null)
        } catch (e: SecurityException) {
            throw IllegalStateException("没有该文件夹的访问权限，请重新选择文件夹", e)
        }
        cursor?.use { c ->
            val idIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            while (c.moveToNext()) {
                val id = c.getString(idIdx) ?: continue
                val name = c.getString(nameIdx) ?: continue
                val mime = if (c.isNull(mimeIdx)) "" else c.getString(mimeIdx).orEmpty()
                val size = if (sizeIdx < 0 || c.isNull(sizeIdx)) 0L else c.getLong(sizeIdx)
                result += DocNode(
                    docId = id,
                    name = name,
                    isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                    size = size,
                    uri = documentUri(treeUri, id),
                )
            }
        }
        return result
    }
}
