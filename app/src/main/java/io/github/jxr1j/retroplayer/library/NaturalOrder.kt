package io.github.jxr1j.retroplayer.library

import java.text.Collator
import java.util.Locale

/** Sortiert so, wie Menschen es erwarten: «Titel 2» vor «Titel 10», «Ärzte» bei A. */
class NaturalOrder : Comparator<String> {
    // Collator ist nicht threadsicher, deshalb hat jede Instanz ihren eigenen.
    private val collator = Collator.getInstance(Locale.GERMAN).apply { strength = Collator.SECONDARY }

    override fun compare(a: String, b: String): Int {
        val left = chunks(a)
        val right = chunks(b)
        for (i in 0 until minOf(left.size, right.size)) {
            val result = compareChunks(left[i], right[i])
            if (result != 0) return result
        }
        val bySize = left.size.compareTo(right.size)
        return if (bySize != 0) bySize else a.compareTo(b)
    }

    private fun compareChunks(a: String, b: String): Int {
        if (!a[0].isAsciiDigit() || !b[0].isAsciiDigit()) return collator.compare(a, b)
        val x = a.trimStart('0')
        val y = b.trimStart('0')
        return if (x.length != y.length) x.length.compareTo(y.length) else x.compareTo(y)
    }

    private fun chunks(text: String): List<String> {
        val result = mutableListOf<String>()
        var start = 0
        for (i in 1..text.length) {
            if (i == text.length || text[i].isAsciiDigit() != text[start].isAsciiDigit()) {
                result += text.substring(start, i)
                start = i
            }
        }
        return result
    }

    private fun Char.isAsciiDigit() = this in '0'..'9'
}
