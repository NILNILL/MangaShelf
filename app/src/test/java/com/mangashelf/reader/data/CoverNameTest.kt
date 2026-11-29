package com.mangashelf.reader.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverNameTest {

    @Test
    fun iconIsACover() {
        assertTrue(MangaRepository.isCoverName("icon.jpg"))
        assertTrue(MangaRepository.isCoverName("ICON.PNG"))
        assertTrue(MangaRepository.isCoverName("封面.webp"))
        assertTrue(MangaRepository.isCoverName("cover.jpeg"))
    }

    @Test
    fun pageNamesAreNotCovers() {
        assertFalse(MangaRepository.isCoverName("icon_01.jpg"))
        assertFalse(MangaRepository.isCoverName("001.jpg"))
        assertFalse(MangaRepository.isCoverName("0001.png"))
        assertFalse(MangaRepository.isCoverName("cover_page.jpg"))
    }

    @Test
    fun nonImageIsNeverACover() {
        assertFalse(MangaRepository.isCoverName("icon.pdf"))
        assertFalse(MangaRepository.isCoverName("icon"))
        assertFalse(MangaRepository.isCoverName(null))
    }
}
