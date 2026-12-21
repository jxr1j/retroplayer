package io.github.jxr1j.retroplayer.library

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TrackCollectorTest {
    private fun file(id: String, name: String = id) = DocEntry(id, name, isFolder = false, mime = null, size = 5, modified = 7)
    private fun folder(id: String, name: String = id) = DocEntry(id, name, isFolder = true)

    private fun collect(tree: Map<String, List<DocEntry>>) =
        runBlocking { collectTracks("root", uriOf = { "uri:$it" }, childrenOf = { tree[it] ?: throw IOException(it) }) }

    @Test
    fun `zuerst die Dateien, dann die Unterordner, in natürlicher Reihenfolge`() {
        val result = collect(
            mapOf(
                "root" to listOf(folder("CD 10"), folder("CD 2"), file("10.mp3"), file("2.mp3"), file("cover.jpg")),
                "CD 2" to listOf(file("b.flac"), folder("Bonus"), file("a.flac")),
                "Bonus" to listOf(file("x.ogg")),
                "CD 10" to listOf(file("z.wma")),
            ),
        )
        assertEquals(
            listOf("" to "2.mp3", "" to "10.mp3", "CD 2" to "a.flac", "CD 2" to "b.flac", "CD 2/Bonus" to "x.ogg", "CD 10" to "z.wma"),
            result.tracks.map { it.path to it.name },
        )
        assertEquals("uri:2.mp3", result.tracks.first().uri)
        assertEquals(5L, result.tracks.first().size)
    }

    @Test
    fun `nicht unterstützte Dateien werden gezählt`() {
        val result = collect(mapOf("root" to listOf(file("a.ape"), file("b.wv"), file("c.mp3"))))
        assertEquals(2, result.unsupported)
        assertEquals(1, result.tracks.size)
    }

    @Test
    fun `im Kreis verlinkte und versteckte Ordner werden übergangen`() {
        val result = collect(
            mapOf(
                "root" to listOf(folder("a"), folder("t", ".trash")),
                "a" to listOf(folder("root"), file("x.mp3")),
            ),
        )
        assertEquals(listOf("x.mp3"), result.tracks.map { it.name })
    }

    @Test
    fun `sehr tiefe Verschachtelung ist kein Problem`() {
        val tree = (0 until 2_000).associate { i -> (if (i == 0) "root" else "f$i") to listOf(folder("f${i + 1}", "f"), file("$i.mp3")) } +
            ("f2000" to emptyList())
        assertEquals(2_000, collect(tree).tracks.size)
    }

    @Test
    fun `nicht erreichbarer Ordner meldet einen Fehler`() {
        assertThrows(IOException::class.java) { collect(emptyMap()) }
    }
}
