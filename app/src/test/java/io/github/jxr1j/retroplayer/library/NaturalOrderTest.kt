package io.github.jxr1j.retroplayer.library

import org.junit.Assert.assertEquals
import org.junit.Test

class NaturalOrderTest {
    private fun sorted(vararg names: String) = names.toList().shuffled().sortedWith(NaturalOrder())

    @Test
    fun `Zahlen zählen als Zahlen`() =
        assertEquals(listOf("Titel 1", "Titel 2", "Titel 10"), sorted("Titel 10", "Titel 2", "Titel 1"))

    @Test
    fun `führende Nullen stören nicht`() =
        assertEquals(listOf("01 A", "2 B", "03 C", "10 D"), sorted("01 A", "2 B", "03 C", "10 D"))

    @Test
    fun `Gross- und Kleinschreibung und Umlaute werden eingereiht`() =
        assertEquals(listOf("abba", "Ärzte", "Beatles", "zappa"), sorted("zappa", "Beatles", "Ärzte", "abba"))

    @Test
    fun `sehr lange Zahlen laufen nicht über`() =
        assertEquals(listOf("99999999999999999998", "99999999999999999999"), sorted("99999999999999999999", "99999999999999999998"))

    @Test
    fun `leerer Name kommt zuerst`() = assertEquals(listOf("", "a"), sorted("a", ""))
}
