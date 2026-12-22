package io.github.jxr1j.retroplayer.download

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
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
import androidx.test.ext.junit.runners.AndroidJUnit4

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DownloadsTest {
    @get:Rule val folder = TemporaryFolder()
    private val first = Hit("https://y/1", "Eins", "Blur", "Blur", 1000)
    private val second = Hit("https://y/2", "Zwei", "Blur", "Blur", 1000)
    private val saved = mutableListOf<String>()
    private var starts = 0
    private var refreshed = 0
    private var problem: Exception? = null
    private var onAudio: (Hit) -> Unit = {}

    private val source = object : MusicSource {
        override fun search(text: String, kind: SearchKind) = throw AssertionError()
        override fun audioUrl(hit: Hit): String {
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

    private fun TestScope.downloads(save: (File, String) -> String = { file, name -> saved += "$name=${file.readText()}"; "uri:$name" }) = Downloads(
        this, source, Http { Answer(it.encodeToByteArray()) }, folder.root,
        { from, to, hit -> to.writeText("${from.readText()} ${hit.artist}") }, save, { starts++ }, { refreshed++ },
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
        val downloads = downloads { file, name -> if (saved.isEmpty() && "Eins" in name) { saved += "Fehler"; throw SaveException("Kein Platz") } else "uri:$name" }
        downloads.start(first)
        downloads.start(second)
        advanceUntilIdle()
        assertEquals(DownloadState.Failed("Kein Platz"), downloads.stateOf(first))
        assertTrue(downloads.stateOf(second) is DownloadState.Done)
        downloads.start(first)
        advanceUntilIdle()
        assertTrue(downloads.stateOf(first) is DownloadState.Done)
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
                return HitPage(listOf(first)) { HitPage(listOf(first, second), null) }
            }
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
}
