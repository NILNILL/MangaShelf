package com.mangashelf.reader.data

import android.content.Context
import android.net.Uri
import com.github.junrar.Junrar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Unpacks a comic archive into a temporary directory; the caller then copies the
 * image files into the SAF folder the archive lives in.
 *
 * zip  : JDK ZipInputStream (streamed straight from the content uri)
 * rar  : junrar (RAR4). RAR5 is detected and reported with a clear message.
 * 7z   : Apache Commons Compress.
 */
class ArchiveExtractor(private val context: Context) {

    suspend fun extract(
        uri: Uri,
        fileName: String,
        kind: ArchiveKind,
        workDir: File,
        onDetail: (String) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        workDir.mkdirs()
        val outDir = File(workDir, "out").apply { mkdirs() }
        when (kind) {
            ArchiveKind.ZIP -> extractZip(uri, outDir, onDetail)
            ArchiveKind.RAR -> extractRar(uri, fileName, outDir, workDir, onDetail)
            ArchiveKind.SEVEN_ZIP -> extract7z(uri, fileName, outDir, workDir, onDetail)
        }
        outDir
    }

    private fun extractZip(uri: Uri, outDir: File, onDetail: (String) -> Unit) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法读取压缩包")
        input.use { raw ->
            ZipInputStream(BufferedInputStream(raw)).use { zip ->
                var count = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val relative = safeRelativePath(entry.name)
                        if (relative != null && isImage(relative)) {
                            writeEntry(zip, File(outDir, relative))
                            count++
                            if (count % 8 == 0) onDetail("已解出 $count 张图片")
                        }
                    }
                    zip.closeEntry()
                }
            }
        }
    }

    private fun extractRar(uri: Uri, fileName: String, outDir: File, workDir: File, onDetail: (String) -> Unit) {
        val source = copyToWorkDir(uri, fileName, workDir)
        if (isRar5(source)) {
            throw IllegalStateException(
                "这是 RAR5 格式，当前版本只能解 RAR4。请改用 ZIP / 7Z，或在电脑上重新打包成 ZIP。",
            )
        }
        onDetail("正在解压 RAR…")
        Junrar.extract(source, outDir)
    }

    private fun extract7z(uri: Uri, fileName: String, outDir: File, workDir: File, onDetail: (String) -> Unit) {
        val source = copyToWorkDir(uri, fileName, workDir)
        onDetail("正在解压 7Z…")
        SevenZFile(source).use { sevenZip ->
            var count = 0
            for (entry in sevenZip.entries) {
                if (entry.isDirectory) continue
                val relative = safeRelativePath(entry.name) ?: continue
                if (!isImage(relative)) continue
                val target = File(outDir, relative)
                target.parentFile?.mkdirs()
                sevenZip.getInputStream(entry).use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
                count++
                if (count % 8 == 0) onDetail("已解出 $count 张图片")
            }
        }
    }

    private fun writeEntry(input: InputStream, target: File) {
        target.parentFile?.mkdirs()
        FileOutputStream(target).use { output -> input.copyTo(output) }
    }

    private fun copyToWorkDir(uri: Uri, fileName: String, workDir: File): File {
        val extension = fileName.substringAfterLast('.', "bin").lowercase()
        val target = File(workDir, "source.$extension")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("无法读取压缩包")
        return target
    }

    private fun isRar5(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val header = ByteArray(8)
            val read = input.read(header)
            read >= 8 &&
                header[0] == 0x52.toByte() && header[1] == 0x61.toByte() && // R a
                header[2] == 0x72.toByte() && header[3] == 0x21.toByte() && // r !
                header[4] == 0x1A.toByte() && header[5] == 0x07.toByte() &&
                header[6] == 0x01.toByte()
        }
    }.getOrDefault(false)

    /** Rejects absolute paths, drive letters and `..` so an archive cannot escape the temp dir. */
    private fun safeRelativePath(rawName: String): String? {
        val normalized = rawName.replace('\\', '/').trim().removePrefix("/")
        if (normalized.isBlank()) return null
        if (normalized.contains("..")) return null
        if (normalized.startsWith("__MACOSX/")) return null
        val fileName = normalized.substringAfterLast('/')
        if (fileName.startsWith("._") || fileName.startsWith(".")) return null
        return normalized
    }

    private fun isImage(name: String): Boolean = MangaRepository.isImageName(name)
}
