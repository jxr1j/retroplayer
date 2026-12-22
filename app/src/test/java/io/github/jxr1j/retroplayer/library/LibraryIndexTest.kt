package io.github.jxr1j.retroplayer.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryIndexTest {
    private fun track(path: String, tags: Tags? = null, tree: String = "t") =
        Track("content://a/tree/$tree/document/$path", path.substringAfterLast('/'), path.substringBeforeLast('/', ""), tags = tags)

    private fun index(vararg tracks: Track) = LibraryIndex(listOf(MusicFolder("content://a/tree/t", "Musik", tracks.toList())))

    @Test
    fun `Album sortiert nach CD und Titelnummer`() {
        val album = index(
            track("Doppel/CD 2/a.mp3", Tags("D", "X", "Doppel", disc = 2, number = 1)),
            track("Doppel/CD 1/b.mp3", Tags("B", "X", "Doppel", disc = 1, number = 2)),
            track("Doppel/CD 1/c.mp3", Tags("A", "X", "Doppel", disc = 1, number = 1)),
        ).albums.single()
        assertEquals(listOf("A", "B", "D"), album.tracks.map { it.title })
        assertEquals("X", album.detail)
    }

    @Test
    fun `gleichnamige Alben verschiedener Interpreten bleiben getrennt`() {
        val albums = index(
            track("Queen/1.mp3", Tags("a", "Queen", "Greatest Hits")),
            track("ABBA/1.mp3", Tags("b", "ABBA", "Greatest Hits")),
            track("Sampler/1.mp3", Tags("c", "Eins", "Hits 99")),
            track("Sampler/2.mp3", Tags("d", "Zwei", "Hits 99")),
        ).albums
        assertEquals(listOf("Greatest Hits" to "ABBA", "Greatest Hits" to "Queen", "Hits 99" to "Verschiedene"), albums.map { it.name to it.detail })
    }

    @Test
    fun `Interpreten unabhängig von Gross- und Kleinschreibung`() {
        val artist = index(
            track("1.mp3", Tags("a", "Die Ärzte", "Zwei")), track("2.mp3", Tags("b", "die ärzte", "Eins")), track("3.mp3"),
        ).artists.single()
        assertEquals("2 Titel · 2 Alben", artist.detail)
        assertEquals(listOf("b", "a"), artist.tracks.map { it.title })
    }

    @Test
    fun `Suche findet Wörter in beliebiger Reihenfolge ohne Akzente`() {
        val index = index(track("1.mp3", Tags("Déjà Vu", "Beyoncé", "B'Day")), track("2.mp3", Tags("Halo", "Beyoncé")), track("Demo.mp3"))
        assertEquals(listOf("Déjà Vu"), index.search("beyonce deja").map { it.title })
        assertEquals(2, index.search("BEYONCÉ").size)
        assertEquals(listOf("Demo"), index.search(" demo ").map { it.title })
        assertTrue(index.search("  ").isEmpty())
        assertTrue(index.search("gibtsnicht").isEmpty())
    }

    @Test
    fun `Dateisuche achtet nur auf den Dateinamen und nennt den Ort`() {
        val index = LibraryIndex(
            listOf(
                MusicFolder("content://a/tree/t", "Musik", listOf(track("Alben/10 Déjà Vu.flac", Tags("Ganz anders", "Beyoncé")), track("Alben/9 Halo.mp3"), track("Halo/x.mp3"))),
                MusicFolder("content://a/tree/u", "Download", listOf(track("halo-live.MP3", tree = "u"))),
            ),
        )
        fun found(text: String) = index.searchFiles(text).map { it.track.name to it.place }
        assertEquals(listOf("10 Déjà Vu.flac" to "Musik / Alben"), found("deja 10"))
        assertEquals(listOf("9 Halo.mp3" to "Musik / Alben", "halo-live.MP3" to "Download"), found("HALO"))
        assertEquals(listOf("9 Halo.mp3", "10 Déjà Vu.flac"), index.searchFiles("a").map { it.track.name }.filter { it[0].isDigit() })
        assertEquals(1, found(".flac").size)
        assertTrue("Titel und Interpret zählen hier nicht", found("anders").isEmpty() && found("beyonce").isEmpty())
        assertTrue(found("  ").isEmpty())
    }

    @Test
    fun `Angaben passen, wenn jedes Wort irgendwo vorkommt`() {
        assertTrue(LibraryIndex.matches("vu BEYONCE", "Déjà Vu", "Beyoncé", null))
        assertTrue(!LibraryIndex.matches("vu halo", "Déjà Vu", "Beyoncé"))
        assertTrue("Ohne Suche passt alles", LibraryIndex.matches(" ", "Déjà Vu"))
    }

    @Test
    fun `überlappende Ordner zeigen jede Datei einmal`() {
        val folders = listOf(
            MusicFolder("content://a/tree/t", "Musik", listOf(track("A/1.mp3"))),
            MusicFolder("content://a/tree/u", "A", listOf(track("A/1.mp3", tree = "u"))),
        )
        assertEquals(1, LibraryIndex(folders).tracks.size)
    }

    @Test
    fun `Ordneransicht zeigt nur die nächste Ebene, spielt aber alles darunter`() {
        val folder = MusicFolder("t", "Musik", listOf(track("x.mp3"), track("A/1.mp3"), track("A/B/2.mp3"), track("AB/3.mp3")))
        val root = LibraryIndex.browse(folder, "")
        assertEquals(listOf("A" to 2, "AB" to 1), root.folders.map { it.name to it.tracks.size })
        assertEquals(listOf("x.mp3"), root.tracks.map { it.name })
        val a = LibraryIndex.browse(folder, "A")
        assertEquals(listOf("A/B"), a.folders.map { it.path })
        assertEquals(listOf("1.mp3"), a.tracks.map { it.name })
    }

    @Test
    fun `Verschieben in Listen`() {
        assertEquals(listOf("b", "c", "a"), listOf("a", "b", "c").moved(0, 2))
        assertEquals(listOf("c", "a", "b"), listOf("a", "b", "c").moved(2, 0))
        assertEquals(listOf("a"), listOf("a").moved(0, 5))
    }

    @Test
    fun `zwanzigtausend Titel sind schnell aufgebaut`() {
        val tracks = List(20_000) { track("Ordner ${it % 500}/$it.mp3", Tags("Titel $it", "Band ${it % 300}", "Album ${it % 900}", number = it % 20)) }
        val start = System.nanoTime()
        assertEquals(20_000, index(*tracks.toTypedArray()).tracks.size)
        val seconds = (System.nanoTime() - start) / 1e9
        assertTrue("$seconds s", seconds < 10)
    }
}
