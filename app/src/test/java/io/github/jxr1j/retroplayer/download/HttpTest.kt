package io.github.jxr1j.retroplayer.download

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

class HttpTest {
    @get:Rule val folder = TemporaryFolder()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val url get() = "http://127.0.0.1:${server.address.port}/song"
    private val song = Random(1).nextBytes(2_500_000)
    private val ranges = CopyOnWriteArrayList<String>()
    private val target by lazy { File(folder.root, "song") }

    @Before fun start() = server.start()
    @After fun stop() = server.stop(0)

    private fun serve(answer: (HttpExchange) -> Unit) = server.createContext("/song") { exchange -> exchange.use { answer(it) } }

    /** Schickt das verlangte Stück, auf Wunsch nur die ersten [cut] Bytes davon. */
    private fun HttpExchange.sendPart(cut: Int = Int.MAX_VALUE) {
        val range = requestHeaders.getFirst("Range")
        ranges += range
        val (from, to) = range.removePrefix("bytes=").split('-').map(String::toInt)
        val part = song.copyOfRange(from, minOf(to + 1, song.size))
        responseHeaders.add("Content-Range", "bytes $from-${from + part.size - 1}/${song.size}")
        sendResponseHeaders(206, part.size.toLong())
        responseBody.write(part, 0, minOf(cut, part.size))
        responseBody.flush()
    }

    @Test fun `lädt in Stücken und meldet den Fortschritt`() = runTest {
        serve { it.sendPart() }
        val progress = mutableListOf<Float>()
        Http().download(url, target, progress::add)
        assertArrayEquals(song, target.readBytes())
        assertEquals(listOf("bytes=0-1048575", "bytes=1048576-2097151", "bytes=2097152-3145727"), ranges.toList())
        assertEquals(progress.sorted(), progress)
        assertEquals(1f, progress.last())
    }

    @Test fun `macht nach einem Abbruch an derselben Stelle weiter`() = runTest {
        var requests = 0
        serve { if (requests++ == 1) it.sendPart(cut = 300_000) else it.sendPart() }
        Http().download(url, target) {}
        assertArrayEquals(song, target.readBytes())
        assertEquals(4, ranges.size)
    }

    @Test fun `gibt nach mehreren Fehlern auf`() = runTest {
        var requests = 0
        serve { requests++; it.sendResponseHeaders(503, -1) }
        try {
            Http().download(url, target) {}
            fail()
        } catch (e: RejectedException) {
            assertEquals(503, e.code)
        }
        assertEquals(4, requests)
    }

    @Test fun `eine Ablehnung wird nicht wiederholt`() = runTest {
        var requests = 0
        serve { requests++; it.sendResponseHeaders(403, -1) }
        try {
            Http().download(url, target) {}
            fail()
        } catch (e: RejectedException) {
            assertEquals(403, e.code)
        }
        assertEquals(1, requests)
    }

    @Test fun `bricht sofort ab, wenn der Auftrag beendet wird`() = runTest {
        serve { it.sendPart() }
        val job = kotlinx.coroutines.CompletableDeferred<Unit>()
        try {
            kotlinx.coroutines.withContext(job) { Http().download(url, target) { job.cancel() } }
            fail()
        } catch (_: CancellationException) {
        }
        assertEquals(1, ranges.size)
        assertTrue(target.length() < song.size)
    }

    @Test fun `Anfragen der Bibliothek gehen mit Kopfzeilen und Inhalt durch`() {
        serve { exchange ->
            val sent = exchange.requestBody.readBytes().decodeToString()
            val answer = "${exchange.requestMethod} ${exchange.requestHeaders["X-Test"]} $sent".encodeToByteArray()
            exchange.responseHeaders.add("X-Antwort", "da")
            exchange.sendResponseHeaders(200, answer.size.toLong())
            exchange.responseBody.write(answer)
        }
        val request = Request.newBuilder().post(url, "Grüezi".encodeToByteArray()).setHeader("X-Test", "1").build()
        val response = Http().execute(request)
        assertEquals(200, response.responseCode())
        assertEquals("POST [1] Grüezi", response.responseBody())
        assertEquals("da", response.getHeader("X-Antwort"))
        assertEquals(url, response.latestUrl())
    }

    @Test fun `Fehlerseiten kommen als Antwort, zu viele Anfragen als eigener Fehler`() {
        var code = 404
        serve { it.sendResponseHeaders(code, 4); it.responseBody.write("weg!".encodeToByteArray()) }
        val request = Request.newBuilder().get(url).build()
        assertEquals("weg!", Http().execute(request).responseBody())
        code = 429
        assertThrows(ReCaptchaException::class.java) { Http().execute(request) }
    }

    @Test fun `ohne Verbindung kommt ein Fehler`() {
        server.stop(0)
        assertThrows(IOException::class.java) { Http().execute(Request.newBuilder().get(url).build()) }
    }
}
