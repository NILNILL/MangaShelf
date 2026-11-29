package com.mangashelf.reader.ui

import com.mangashelf.reader.data.ReadingProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LatestProgressTest {

    private fun progress(docId: String, updatedAt: Long, page: Int = 3) = ReadingProgress(
        page = page,
        total = 20,
        updatedAt = updatedAt,
        title = docId,
        docId = docId,
        rootUri = "root",
    )

    @Test
    fun returnsNewestChapterOfThisBook() {
        val map = mapOf(
            "root|A/01.pdf" to progress("01", 100),
            "root|A/02.pdf" to progress("02", 300),
            "root|B/01.pdf" to progress("B1", 900),
        )
        val latest = latestProgressFor(listOf("01", "02"), map)
        assertEquals("02", latest?.docId)
    }

    @Test
    fun ignoresOtherBooks() {
        val map = mapOf("root|B/01.pdf" to progress("B1", 900))
        assertNull(latestProgressFor(listOf("01", "02"), map))
    }

    @Test
    fun emptyBookHasNoProgress() {
        assertNull(latestProgressFor(emptyList(), mapOf("root|A/01.pdf" to progress("01", 100))))
    }
}
