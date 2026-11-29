package com.mangashelf.reader

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File

class MangaApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        prunePdfCacheAsync()
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .crossfade(true)
        .respectCacheHeaders(false)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.3)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(File(cacheDir, "image_cache"))
                .maxSizeBytes(256L * 1024L * 1024L)
                .build()
        }
        .build()

    /**
     * Rendered PDF pages and extracted EPUB images live in the cache dir; keep them
     * bounded so a big library cannot fill the phone.
     */
    private fun prunePdfCacheAsync() {
        Thread {
            runCatching {
                prune(File(cacheDir, "pdf"), 300L * 1024L * 1024L)
                prune(File(cacheDir, "epub_images"), 200L * 1024L * 1024L)
            }
        }.start()
    }

    private fun prune(dir: File, limit: Long) {
        if (!dir.exists()) return
        val files = dir.walkTopDown()
            .filter { it.isFile }
            .sortedBy { it.lastModified() }
            .toList()
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= limit) break
            total -= file.length()
            file.delete()
        }
    }
}
