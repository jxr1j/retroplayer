package io.github.jxr1j.retroplayer.download

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DownloadsTest {
    @get:Rule val folder = TemporaryFolder()
    private val first = Hit("https://y/1", "Eins", "Blur", "Blur", 1000)
    private val second = Hit("https://y/2", "Zwei", "Blur", "Blur", 1000)
    private val saved = mutableListOf<String>()
    private val asked = mutableListOf<String>()
    private val present = mutableMapOf<String, String>()
    private var starts = 0
    private var refreshed = 0
    private var problem: Exception? = null
    private var onAudio: (Hit) -> Unit = {}

    private val source = object : MusicSource {
        override fun search(text: String, kind: SearchKind) = throw AssertionError()
        override fun tracks(album: Album) = throw AssertionError()
        override fun audioUrl(hit: Hit): String {
            asked += hit.title
            onAudio(hit)
            problem?.let { throw it }
            return "https://media/${hit.title}"
        }
    }

    /** Antwortet mit dem Namen des Titels als Inhalt. */
    private class Answer(private val content: ByteArray) : HttpURLConnection(URL("https://media")) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = 206
        override fun getHeaderField(name: String?) = "bytes 0-${content.size - 1}/${content.size}".takeIf { name == "Content-Range" }
        override fun getInputStream(): InputStream = ByteArrayInputStream(content)
    }

    private fun TestScope.downloads(save: (File, String, String?) -> String = { file, name, _ -> saved += "$name=${file.readText()}"; "uri:$name" }) = Downloads(
        this, source, Http { Answer(it.encodeToByteArray()) }, folder.root,
        { from, to, hit -> to.writeText("${from.readText()} ${hit.artist}") }, save, { name, folder -> present["$folder/$name"] }, { starts++ }, { refreshed++ },
        StandardTestDispatcher(testScheduler),
    )

    private fun Downloads.stateOf(hit: Hit) = all.value[hit.url]?.state

    @Test fun `lädt nacheinander, speichert und räumt auf`() = runTest {
        val downloads = downloads()
        downloads.start(first)
        downloads.start(second)
        downloads.start(second)
        assertEquals(DownloadState.Waiting, downloads.stateOf(second))
        advanceUntilIdle()
        assertEquals(listOf("Blur - Eins.m4a=https://media/Eins Blur", "Blur - Zwei.m4a=https://media/Zwei Blur"), saved)
        assertEquals(DownloadState.Done("uri:Blur - Eins.m4a"), downloads.stateOf(first))
        assertEquals(DownloadState.Done("uri:Blur - Zwei.m4a"), downloads.stateOf(second))
        assertEquals(2 to 2, starts to refreshed)
        assertTrue(folder.root.list()!!.isEmpty())
    }

    @Test fun `ein Fehler hält die anderen nicht auf und lässt sich wiederholen`() = runTest {
        val downloads = downloads()
        onAudio = { if (it == first && asked.size == 1) throw PrivateContentException("x") }
        downloads.start(first)
        downloads.start(second)
        advanceUntilIdle()
        assertEquals(DownloadState.Failed("Dieses Video ist privat."), downloads.stateOf(first))
        assertTrue(downloads.stateOf(second) is DownloadState.Done)
        downloads.start(first)
        advanceUntilIdle()
        assertTrue(downloads.stateOf(first) is DownloadState.Done)
        assertTrue(folder.root.list()!!.isEmpty())
    }

    private val album = Album("https://y/a", "Leisure", "Blur")
    private val tracks = (1..4).map { Hit("https://y/$it", "Titel $it", "Blur", "Blur", 1000, album, it) }

    @Test fun `ein Album landet der Reihe nach in seinem Ordner`() = runTest {
        val folders = mutableListOf<String?>()
        val downloads = downloads { _, name, folder -> folders += folder; saved += name; "uri:$name" }
        // Derselbe Titel einzeln geladen liegt anderswo und zählt nicht für das Album.
        downloads.start(tracks[1].copy(album = null, number = 0))
        advanceUntilIdle()
        downloads.start(tracks)
        assertEquals(2, starts)
        advanceUntilIdle()
        assertEquals(listOf("Blur - Titel 2.m4a") + (1..4).map { "0$it Titel $it.m4a" }, saved)
        assertEquals(listOf(null) + List(4) { "Blur - Leisure" }, folders)
        assertTrue(tracks.all { downloads.all.value[it.key]?.state is DownloadState.Done })
        // Fertige Titel lädt ein zweiter Auftrag nicht noch einmal.
        downloads.start(tracks)
        advanceUntilIdle()
        assertEquals(5, asked.size)
    }

    @Test fun `ein unterbrochenes Album lädt nur, was noch fehlt`() = runTest {
        present["Blur - Leisure/01 Titel 1.m4a"] = "uri:da"
        // Einzelne Lieder dürfen gleich heissen und doch andere sein.
        present["null/Blur - Eins.m4a"] = "uri:anderes"
        val downloads = downloads()
        downloads.start(tracks)
        downloads.start(first)
        advanceUntilIdle()
        assertEquals(DownloadState.Done("uri:da"), downloads.all.value[tracks[0].key]?.state)
        assertEquals(listOf("Titel 2", "Titel 3", "Titel 4", "Eins"), asked)
    }

    @Test fun `sperrt YouTube, ist kein Netz oder kein Platz da, warten die übrigen nicht vergeblich`() = runTest {
        for (error in listOf(SignInConfirmNotBotException("x"), UnknownHostException("x"), SaveException("Kein Platz"))) {
            asked.clear()
            val downloads = downloads()
            onAudio = { if (it == tracks[1]) throw error }
            downloads.start(tracks)
            advanceUntilIdle()
            assertEquals(listOf("Titel 1", "Titel 2"), asked)
            assertTrue(downloads.all.value[tracks[0].key]?.state is DownloadState.Done)
            assertEquals(List(3) { DownloadState.Failed(YouTube.explain(error)) }, tracks.drop(1).map { downloads.all.value[it.key]?.state })
            // Danach geht es normal weiter.
            onAudio = {}
            downloads.start(tracks)
            advanceUntilIdle()
            assertTrue(tracks.all { downloads.all.value[it.key]?.state is DownloadState.Done })
        }
    }

    @Test fun `ein Album lässt sich mittendrin abbrechen`() = runTest {
        val downloads = downloads()
        onAudio = { if (it == tracks[1]) downloads.cancel(tracks) }
        downloads.start(tracks)
        advanceUntilIdle()
        assertEquals(listOf(tracks[0].key), downloads.all.value.keys.toList())
        assertEquals(listOf("Titel 1", "Titel 2"), asked)
        assertTrue(folder.root.list()!!.isEmpty())
    }

    @Test fun `auch Laufzeitfehler der Bibliothek beenden die App nicht`() = runTest {
        problem = IllegalStateException("Antwort passt nicht")
        val downloads = downloads()
        downloads.start(first)
        advanceUntilIdle()
        assertTrue(downloads.stateOf(first) is DownloadState.Failed)
    }

    @Test fun `Abbrechen entfernt den Titel und macht Platz für den nächsten`() = runTest {
        val downloads = downloads()
        onAudio = { if (it == first) downloads.cancel(first) }
        downloads.start(first)
        downloads.start(second)
        advanceUntilIdle()
        assertEquals(listOf("Blur - Zwei.m4a=https://media/Zwei Blur"), saved)
        assertEquals(null, downloads.stateOf(first))
        assertTrue(downloads.stateOf(second) is DownloadState.Done)
        // Ein fertiger Titel bleibt stehen.
        downloads.cancel(second)
        assertTrue(downloads.stateOf(second) is DownloadState.Done)
    }

    @Test fun `die Suche zeigt Treffer, hängt weitere an und erklärt Fehler`() = runTest {
        val asked = mutableListOf<String>()
        val pages = object : MusicSource {
            override fun search(text: String, kind: SearchKind): HitPage {
                asked += "$text $kind"
                if (text == "kaputt") throw IOException("reset")
                if (text == "leer") return HitPage(emptyList(), null)
                return HitPage(listOf(first), { HitPage(listOf(first, second), null) })
            }
            override fun tracks(album: Album) = throw AssertionError()
            override fun audioUrl(hit: Hit) = throw AssertionError()
        }
        val search = YouTubeSearch(this, pages, StandardTestDispatcher(testScheduler))
        search.search("  blur ")
        assertTrue(search.state.value.busy)
        advanceUntilIdle()
        assertEquals(SearchState("blur", SearchKind.SONGS, listOf(first), hasMore = true), search.state.value)
        search.more()
        advanceUntilIdle()
        assertEquals(SearchState("blur", SearchKind.SONGS, listOf(first, second)), search.state.value)
        search.search("leer", SearchKind.VIDEOS)
        advanceUntilIdle()
        assertEquals("Nichts gefunden zu «leer».", search.state.value.problem)
        search.search("kaputt")
        advanceUntilIdle()
        assertTrue("abgebrochen" in search.state.value.problem!!)
        search.search(" ")
        advanceUntilIdle()
        assertEquals(SearchState(kind = SearchKind.VIDEOS), search.state.value)
        assertEquals(listOf("blur SONGS", "leer VIDEOS", "kaputt VIDEOS"), asked)
    }

    @Test fun `ein Link führt direkt zur Playlist oder zum Video`() = runTest {
        val list = Album("l", "Zum Üben", "", playlist = true)
        var answer = HitPage(emptyList(), null, listOf(list), OpenAlbum(list, tracks))
        val asked = mutableListOf<YouTubeLink>()
        val pages = object : MusicSource {
            override fun search(text: String, kind: SearchKind) = throw AssertionError("Links werden nicht gesucht")
            override fun follow(link: YouTubeLink): HitPage {
                asked += link
                if (link.list == "WL") throw LinkException("Privat")
                return answer
            }
            override fun tracks(album: Album) = throw AssertionError("Die Titel sind schon da")
            override fun audioUrl(hit: Hit) = throw AssertionError()
        }
        val search = YouTubeSearch(this, pages, StandardTestDispatcher(testScheduler))
        search.search("https://www.youtube.com/playlist?list=PL0123456789")
        advanceUntilIdle()
        assertEquals(listOf(YouTubeLink(list = "PL0123456789")), asked)
        assertEquals(OpenAlbum(list, tracks), search.state.value.open)
        search.close()
        assertEquals("Zurück steht die Playlist als Treffer da", listOf(list), search.state.value.albums)

        answer = HitPage(emptyList(), null, listOf(list), OpenAlbum(list))
        search.search("https://www.youtube.com/playlist?list=PL0123456789")
        advanceUntilIdle()
        assertTrue("Playlist" in search.state.value.open!!.problem!!)

        answer = HitPage(listOf(first), null, listOf(list))
        search.search("https://youtu.be/dQw4w9WgXcQ?list=PL0123456789")
        advanceUntilIdle()
        assertEquals(null, search.state.value.open)
        assertEquals(listOf(first) to listOf(list), search.state.value.hits to search.state.value.albums)

        search.search("https://www.youtube.com/playlist?list=WL")
        advanceUntilIdle()
        assertEquals("Privat", search.state.value.problem)
    }

    @Test fun `ein Album öffnet seine Titelliste`() = runTest {
        var answer: () -> List<Hit> = { tracks }
        val pages = object : MusicSource {
            override fun search(text: String, kind: SearchKind) = HitPage(emptyList(), null, listOf(this@DownloadsTest.album))
            override fun tracks(album: Album) = answer()
            override fun audioUrl(hit: Hit) = throw AssertionError()
        }
        val search = YouTubeSearch(this, pages, StandardTestDispatcher(testScheduler))
        search.search("blur", SearchKind.ALBUMS)
        advanceUntilIdle()
        assertEquals(SearchState("blur", SearchKind.ALBUMS, albums = listOf(album)), search.state.value)
        search.open(album)
        assertEquals(OpenAlbum(album, busy = true), search.state.value.open)
        advanceUntilIdle()
        assertEquals(OpenAlbum(album, tracks), search.state.value.open)
        search.close()
        assertEquals(null, search.state.value.open)
        // Wer zurückgeht, bevor die Liste da ist, landet nicht doch noch im Album.
        search.open(album)
        search.close()
        advanceUntilIdle()
        assertEquals(null, search.state.value.open)

        answer = { throw UnknownHostException("x") }
        search.open(album)
        advanceUntilIdle()
        assertTrue("online" in search.state.value.open!!.problem!!)
        answer = { emptyList() }
        search.open(album)
        advanceUntilIdle()
        assertTrue("kein" in search.state.value.open!!.problem!!)
        assertEquals("Die Treffer bleiben", listOf(album), search.state.value.albums)
    }
}
