package com.mangashelf.reader.util

import org.junit.Assert.assertEquals
import org.junit.Test

class NaturalOrderTest {

    private fun sort(names: List<String>): List<String> = names.sortedWith(NaturalOrder)

    @Test
    fun numbersSortNumerically() {
        assertEquals(
            listOf("1.jpg", "2.jpg", "10.jpg", "20.jpg"),
            sort(listOf("10.jpg", "2.jpg", "20.jpg", "1.jpg")),
        )
    }

    @Test
    fun zeroPaddedNamesKeepOrder() {
        assertEquals(
            listOf("001.png", "002.png", "010.png", "011.png"),
            sort(listOf("010.png", "001.png", "011.png", "002.png")),
        )
    }

    @Test
    fun mixedTextAndNumbers() {
        assertEquals(
            listOf("ch1_p1.jpg", "ch1_p2.jpg", "ch2_p1.jpg", "ch10_p1.jpg"),
            sort(listOf("ch10_p1.jpg", "ch2_p1.jpg", "ch1_p2.jpg", "ch1_p1.jpg")),
        )
    }

    @Test
    fun folderNamesWithNumbers() {
        assertEquals(
            listOf("Vol 2", "Vol 10", "Vol 100"),
            sort(listOf("Vol 100", "Vol 10", "Vol 2")),
        )
    }

    @Test
    fun comparisonIgnoresCase() {
        assertEquals(0, NaturalOrder.compare("Chapter.JPG", "chapter.jpg"))
    }

    @Test
    fun shorterNameSortsFirstWhenPrefixMatches() {
        assertEquals(listOf("a", "a1"), sort(listOf("a1", "a")))
    }

    @Test
    fun sameNumericValuePrefersFewerDigits() {
        // "7" before "07" keeps the order stable no matter what the provider returns.
        assertEquals(listOf("7.jpg", "07.jpg"), sort(listOf("07.jpg", "7.jpg")))
    }
}
