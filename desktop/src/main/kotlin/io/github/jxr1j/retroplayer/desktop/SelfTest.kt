package io.github.jxr1j.retroplayer.desktop

import io.github.jxr1j.retroplayer.download.Http
import io.github.jxr1j.retroplayer.download.SearchKind
import io.github.jxr1j.retroplayer.download.YouTube
import io.github.jxr1j.retroplayer.download.YouTubeLink
import io.github.jxr1j.retroplayer.playback.AudioSource
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Prüft das fertig verpackte Programm: `Yuamp.exe --selbsttest <Ordner mit Musik> <Berichtsdatei>`.
 * So fällt auf, wenn beim Verpacken etwas fehlt, das beim Entwickeln da war.
 */
object SelfTest {
    fun run(music: File, report: File): Int {
        var failed = 0
        val lines = mutableListOf<String>()
        fun test(name: String, network: Boolean = false, action: () -> String) {
            lines += try {
                "OK $name: ${action()}"
            } catch (e: IOException) {
                // Weist YouTube die Anfrage ab, sagt das nichts über das Programm. Fehlt ihm die Verschlüsselung, schon.
                val ours = !network || e is SSLException
                if (ours) failed++
                "${if (ours) "FEHLER" else "HINWEIS"} $name: $e"
            } catch (e: Throwable) {
                failed++
                "FEHLER $name: $e"
            }
        }
        for (file in music.listFiles().orEmpty().filter { it.isFile }.sortedBy { it.name }) test(file.name) {
            AudioSource(file.path).use { source ->
                var frames = 0L
                while (true) frames += (source.read() ?: break).let { it.remaining() / 2 / source.channels }
                check(frames > source.sampleRate / 10) { "Zu wenig Ton" }
                "${source.info.codec}, ${frames * 1_000 / source.sampleRate} ms"
            }
        }
        test("Ordnerdialog") { check(FolderDialog.isAvailable()); "vorhanden" }
        if (isWindows) test("Medientasten") {
            val ready = CountDownLatch(1)
            var keys = 0
            MediaKeys.listen({}, {}, {}, {}) { keys = it; ready.countDown() }
            check(ready.await(5, TimeUnit.SECONDS) && keys == 4) { "$keys von 4" }
            "$keys Tasten"
        }
        test("YouTube-Suche", network = true) { "${YouTube(Http()).search("beethoven", SearchKind.SONGS).hits.size.also { check(it > 0) }} Treffer" }
        test("Link zur Playlist", network = true) {
            val source = YouTube(Http())
            val link = YouTubeLink.find(source.search("beethoven", SearchKind.ALBUMS).albums.first().url)!!
            "${source.follow(link).open!!.tracks.size.also { check(it > 0) }} Titel"
        }
        report.writeText(lines.joinToString("\n") + "\n")
        return failed
    }
}
