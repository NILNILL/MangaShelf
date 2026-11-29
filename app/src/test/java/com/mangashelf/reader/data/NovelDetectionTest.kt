package com.mangashelf.reader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelDetectionTest {

    @Test
    fun detectsEpubAndTxt() {
        assertTrue(MangaRepository.isNovelName("第一卷.epub"))
        assertTrue(MangaRepository.isNovelName("chapter 01.TXT"))
        assertTrue(MangaRepository.isNovelName("a.b.epub"))
    }

    @Test
    fun ignoresOtherFiles() {
        assertFalse(MangaRepository.isNovelName("001.jpg"))
        assertFalse(MangaRepository.isNovelName("vol1.pdf"))
        assertFalse(MangaRepository.isNovelName("archive.zip"))
        assertFalse(MangaRepository.isNovelName(null))
    }
}
