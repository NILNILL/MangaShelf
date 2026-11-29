package com.mangashelf.reader.util

import java.util.Comparator

/**
 * Human friendly ordering for file names: "2.jpg" sorts before "10.jpg", and the
 * zero padded variants used by manga scanlators ("001", "002", ...) keep their order.
 */
object NaturalOrder : Comparator<String> {

    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                val endA = endOfDigits(a, i)
                val endB = endOfDigits(b, j)
                val numA = a.substring(i, endA).trimStart('0')
                val numB = b.substring(j, endB).trimStart('0')
                if (numA.length != numB.length) return numA.length - numB.length
                val numeric = numA.compareTo(numB)
                if (numeric != 0) return numeric
                // Same value, e.g. "7" vs "007": fewer leading zeros first so the
                // ordering is stable rather than provider dependent.
                val width = (endA - i) - (endB - j)
                if (width != 0) return width
                i = endA
                j = endB
            } else {
                val text = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (text != 0) return text
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }

    private fun endOfDigits(s: String, from: Int): Int {
        var k = from
        while (k < s.length && s[k].isDigit()) k++
        return k
    }
}

fun <T> Iterable<T>.sortedNaturally(selector: (T) -> String): List<T> =
    sortedWith(Comparator { left, right -> NaturalOrder.compare(selector(left), selector(right)) })
