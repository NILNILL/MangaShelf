package com.mangashelf.reader.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * Turns an epub/txt file into a list of renderable blocks (text paragraphs and
 * inline images) so the reader can show real book layouts, not just plain lines.
 */
class NovelLoader(private val context: Context) {

    private val imageDir: File by lazy {
        File(context.cacheDir, "epub_images").apply { if (!exists()) mkdirs() }
    }

    suspend fun load(uri: Uri, name: String, size: Long): List<NovelBlock> = withContext(Dispatchers.IO) {
        if (name.endsWith(".epub", ignoreCase = true)) {
            loadEpub(uri, size)
        } else {
            loadTxt(uri)
        }
    }

    // ------------------------------------------------------------------- txt

    private fun loadTxt(uri: Uri): List<NovelBlock> {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取文件")
        if (bytes.isEmpty()) return emptyList()
        return decode(bytes).split('\n').flatMap { textBlocks(it) }
    }

    private fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (e: CharacterCodingException) {
            // Most Chinese txt files that are not UTF-8 are GBK/GB18030.
            val gb = runCatching { Charset.forName("GB18030") }.getOrNull()
                ?: runCatching { Charset.forName("GBK") }.getOrNull()
            if (gb != null) String(bytes, gb) else String(bytes, Charsets.ISO_8859_1)
        }
    }

    // ------------------------------------------------------------------ epub

    private fun loadEpub(uri: Uri, size: Long): List<NovelBlock> {
        val file = cachedEpub(uri, size)
        ZipFile(file).use { zip ->
            val rootPath = readRootPath(zip) ?: throw IllegalStateException("EPUB 缺少 container.xml")
            val opfEntry = zip.getEntry(rootPath) ?: throw IllegalStateException("EPUB 结构异常")
            val opf = Jsoup.parse(
                ByteArrayInputStream(zip.getInputStream(opfEntry).readBytes()),
                null,
                "",
                Parser.xmlParser(),
            )

            val manifest = HashMap<String, String>()
            opf.select("manifest item").forEach { item ->
                val id = item.attr("id")
                val href = item.attr("href")
                if (id.isNotEmpty() && href.isNotEmpty()) manifest[id] = href
            }
            val baseDir = rootPath.substringBeforeLast('/', "")
            val spine = opf.select("spine itemref")
                .mapNotNull { it.attr("idref").takeIf(String::isNotEmpty) }

            val blocks = ArrayList<NovelBlock>()
            for (idref in spine) {
                val href = manifest[idref] ?: continue
                val path = resolvePath(baseDir, href)
                val entry = zip.getEntry(path) ?: zip.getEntry(path.substringBefore('#')) ?: continue
                val bytes = zip.getInputStream(entry).readBytes()
                blocks += extractBlocks(zip, entry.name, bytes)
            }
            if (blocks.isEmpty()) throw IllegalStateException("EPUB 里没有找到正文")
            return blocks
        }
    }

    private fun readRootPath(zip: ZipFile): String? {
        val container = zip.getEntry("META-INF/container.xml") ?: return null
        val xml = Jsoup.parse(
            ByteArrayInputStream(zip.getInputStream(container).readBytes()),
            null,
            "",
            Parser.xmlParser(),
        )
        return xml.selectFirst("rootfile")?.attr("full-path")?.takeIf { it.isNotBlank() }
    }

    private fun extractBlocks(zip: ZipFile, docPath: String, bytes: ByteArray): List<NovelBlock> {
        val html = Jsoup.parse(ByteArrayInputStream(bytes), null, "")
        val body = html.body() ?: html
        val out = ArrayList<NovelBlock>()
        val baseDir = docPath.substringBeforeLast('/', "")
        walk(body, baseDir, zip, out)
        if (out.isEmpty()) {
            val text = body.text().trim()
            if (text.isNotEmpty()) out += textBlocks(text)
        }
        return out
    }

    /** Emits blocks in document order; images are cached as files for Coil. */
    private fun walk(parent: Element, baseDir: String, zip: ZipFile, out: MutableList<NovelBlock>) {
        for (child in parent.children()) {
            val tag = child.tagName().lowercase()
            when {
                tag == "img" -> emitImage(child, baseDir, zip, out)
                tag in TEXT_TAGS -> {
                    val text = child.text().trim()
                    if (text.isNotEmpty()) {
                        out += textBlocks(text, heading = tag in HEADING_TAGS)
                    }
                    if (child.select("img").isNotEmpty()) {
                        child.select("img").forEach { emitImage(it, baseDir, zip, out) }
                    }
                }
                else -> walk(child, baseDir, zip, out)
            }
        }
    }

    private fun emitImage(img: Element, baseDir: String, zip: ZipFile, out: MutableList<NovelBlock>) {
        val src = img.attr("src").ifBlank { img.attr("data-src") }.trim()
        if (src.isEmpty() || src.startsWith("data:")) return
        val path = resolvePath(baseDir, src)
        val entry = runCatching { zip.getEntry(path) }.getOrNull() ?: return
        val data = runCatching { zip.getInputStream(entry).readBytes() }.getOrNull() ?: return
        if (data.size < 512) return
        val ext = path.substringAfterLast('.', "jpg")
            .lowercase()
            .filter { it.isLetterOrDigit() }
            .take(5)
            .ifBlank { "jpg" }
        val file = File(imageDir, sha1(data) + "." + ext)
        if (!file.exists()) {
            runCatching { file.writeBytes(data) }
        }
        if (file.exists() && file.length() > 0L) {
            out += NovelBlock.Image(file.absolutePath)
        }
    }

    private fun resolvePath(baseDir: String, href: String): String {
        val clean = href.substringBefore('#').substringBefore('?')
        val joined = when {
            clean.startsWith("/") -> clean.removePrefix("/")
            baseDir.isBlank() -> clean
            else -> "$baseDir/$clean"
        }
        val parts = ArrayDeque<String>()
        for (segment in joined.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(segment)
            }
        }
        return parts.joinToString("/")
    }

    private fun cachedEpub(uri: Uri, size: Long): File {
        val dir = File(context.cacheDir, "epub")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, sha1(uri.toString()) + ".epub")
        if (file.exists() && file.length() > 0L && (size <= 0L || file.length() == size)) {
            return file
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(file).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("无法读取 EPUB")
        return file
    }

    private fun sha1(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun sha1(value: String): String = sha1(value.toByteArray())

    // ------------------------------------------------------------- normalize

    private fun textBlocks(text: String, heading: Boolean = false): List<NovelBlock> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.length <= LONG_PARAGRAPH) {
            return listOf(NovelBlock.Text(trimmed, heading))
        }
        return splitLong(trimmed).map { NovelBlock.Text(it, heading) }
    }

    private fun splitLong(text: String): List<String> {
        val chunks = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            var end = (start + CHUNK).coerceAtMost(text.length)
            if (end < text.length) {
                val sentence = text.lastIndexOf('。', end - 1)
                if (sentence > start + CHUNK / 2) end = sentence + 1
            }
            chunks += text.substring(start, end)
            start = end
        }
        return chunks
    }

    private companion object {
        const val LONG_PARAGRAPH = 1600
        const val CHUNK = 800
        val TEXT_TAGS = setOf(
            "p", "h1", "h2", "h3", "h4", "h5", "h6",
            "li", "blockquote", "pre", "td", "dd", "dt",
        )
        val HEADING_TAGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")
    }
}
