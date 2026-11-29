package com.mangashelf.reader.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Renders PDF pages to JPEG files in the cache so the rest of the app (Coil,
 * zoom, webtoon layout) can treat them exactly like normal images.
 */
class PdfPageRenderer private constructor(private val context: Context) {

    private val mutex = Mutex()

    fun pageCount(uri: Uri): Int = withPdf(uri) { renderer -> renderer.pageCount } ?: 0

    suspend fun render(uri: Uri, pageIndex: Int, targetWidth: Int): File? = withContext(Dispatchers.IO) {
        val width = targetWidth.coerceIn(480, MAX_WIDTH)
        val dir = cacheDirFor(uri) ?: return@withContext null
        val out = File(dir, "p${pageIndex}_w${width}.jpg")
        if (out.exists() && out.length() > 0L) return@withContext out

        mutex.withLock {
            if (out.exists() && out.length() > 0L) return@withLock out
            if (!dir.exists() && !dir.mkdirs()) return@withLock null
            val rendered = withPdf(uri) { renderer ->
                if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withPdf false
                var page: PdfRenderer.Page? = null
                var bitmap: Bitmap? = null
                try {
                    page = renderer.openPage(pageIndex)
                    val height = (width.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    FileOutputStream(out).use { stream ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)
                    }
                    true
                } finally {
                    runCatching { page?.close() }
                    runCatching { bitmap?.recycle() }
                }
            } ?: false
            if (rendered && out.exists() && out.length() > 0L) out else null
        }
    }

    private fun <T> withPdf(uri: Uri, block: (PdfRenderer) -> T): T? {
        // Attempt 1: the SAF descriptor. Attempt 2: a local copy, for providers
        // that hand out a non-seekable pipe (PdfRenderer needs a real fd).
        for (attempt in 0..1) {
            var descriptor: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                descriptor = if (attempt == 0) {
                    context.contentResolver.openFileDescriptor(uri, "r")
                } else {
                    val copy = copyToCache(uri) ?: return null
                    ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY)
                }
                if (descriptor == null) continue
                renderer = PdfRenderer(descriptor)
                return block(renderer)
            } catch (e: Throwable) {
                // Try the next strategy.
            } finally {
                runCatching { renderer?.close() }
                runCatching { descriptor?.close() }
            }
        }
        return null
    }

    private fun copyToCache(uri: Uri): File? {
        val dir = File(context.cacheDir, "pdf_src")
        if (!dir.exists() && !dir.mkdirs()) return null
        val file = File(dir, sha1(uri.toString()) + ".pdf")
        if (file.exists() && file.length() > 0L) return file
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output -> input.copyTo(output) }
            }
            file.takeIf { it.exists() && it.length() > 0L }
        }.getOrNull()
    }

    private fun cacheDirFor(uri: Uri): File? {
        val dir = File(context.cacheDir, "pdf/" + sha1(uri.toString()))
        return if (dir.exists() || dir.mkdirs()) dir else null
    }

    private fun sha1(value: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_WIDTH = 2000

        @Volatile
        private var instance: PdfPageRenderer? = null

        fun get(context: Context): PdfPageRenderer =
            instance ?: synchronized(this) {
                instance ?: PdfPageRenderer(context.applicationContext).also { instance = it }
            }
    }
}
