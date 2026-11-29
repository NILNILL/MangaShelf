package com.mangashelf.reader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArchiveKindTest {

    @Test
    fun detectsZipAndCbz() {
        assertEquals(ArchiveKind.ZIP, ArchiveKind.fromFileName("chapter 01.zip"))
        assertEquals(ArchiveKind.ZIP, ArchiveKind.fromFileName("chapter 01.CBZ"))
    }

    @Test
    fun detectsRarAndCbr() {
        assertEquals(ArchiveKind.RAR, ArchiveKind.fromFileName("vol 2.rar"))
        assertEquals(ArchiveKind.RAR, ArchiveKind.fromFileName("vol 2.cbr"))
    }

    @Test
    fun detectsSevenZip() {
        assertEquals(ArchiveKind.SEVEN_ZIP, ArchiveKind.fromFileName("book.7z"))
        assertEquals(ArchiveKind.SEVEN_ZIP, ArchiveKind.fromFileName("book.7Z"))
    }

    @Test
    fun ignoresRegularImages() {
        assertNull(ArchiveKind.fromFileName("001.jpg"))
        assertNull(ArchiveKind.fromFileName("cover.webp"))
        assertNull(ArchiveKind.fromFileName("no-extension"))
    }

    @Test
    fun imageAndPdfDetection() {
        assertEquals(true, MangaRepository.isImageName("001.JPG"))
        assertEquals(true, MangaRepository.isImageName("page.webp"))
        assertEquals(false, MangaRepository.isImageName("chapter.zip"))
        assertEquals(true, MangaRepository.isPdfName("vol 1.PDF"))
        assertEquals(false, MangaRepository.isPdfName("vol 1.jpg"))
    }
}
