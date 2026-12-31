package io.github.jxr1j.retroplayer

import android.os.Bundle
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.jxr1j.retroplayer.download.Http
import io.github.jxr1j.retroplayer.download.SearchKind
import io.github.jxr1j.retroplayer.download.SongFile
import io.github.jxr1j.retroplayer.download.YouTube
import io.github.jxr1j.retroplayer.download.YouTubeLink
import io.github.jxr1j.retroplayer.library.TagReader
import io.github.jxr1j.retroplayer.library.Track
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory

/**
 * Fragt das echte YouTube und meldet Schritt für Schritt, was geht. Schlägt absichtlich nie fehl:
 * YouTube weist Rechenzentren wie die von GitHub oft ab, das sagt nichts über die App.
 */
@RunWith(AndroidJUnit4::class)
class YouTubeLiveTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext

    @Test
    fun searchAndDownload() {
        assumeTrue("Nur mit «-e live 1»", InstrumentationRegistry.getArguments().getString("live") == "1")
        val http = Http()
        val youTube = YouTube(http)
        // Frei lizenzierte Musik (Creative Commons).
        val songs = step("Lieder suchen") { youTube.search("Kevin MacLeod Monkeys Spinning Monkeys", SearchKind.SONGS) }
        step("Mehr Lieder") { songs?.more?.invoke() }
        val videos = step("Videos suchen") { youTube.search("Kevin MacLeod Monkeys Spinning Monkeys", SearchKind.VIDEOS) }
        val albums = step("Alben suchen") { youTube.search("Kevin MacLeod", SearchKind.ALBUMS) }
        albums?.albums?.firstOrNull()?.let { album -> step("Titelliste") { youTube.tracks(album) } }
        // Eine Playlist, wie sie jeder anlegen kann, über ihren Link.
        val address = step("Playlist suchen") {
            ServiceList.YouTube.getSearchExtractor("Kevin MacLeod", listOf(YoutubeSearchQueryHandlerFactory.PLAYLISTS), "").run { fetchPage(); initialPage.items.first().url }
        }
        address?.let(YouTubeLink::find)?.let { link -> step("Link zur Playlist") { youTube.follow(link.copy(video = null)).open!!.run { listOf(album) + tracks } } }
        songs?.hits?.firstOrNull()?.let { hit -> step("Link zum Video") { youTube.follow(YouTubeLink.find(hit.url)!!) } }
        for (hit in listOfNotNull(songs?.hits?.firstOrNull(), videos?.hits?.firstOrNull())) {
            val url = step("Audiospur") { youTube.audioUrl(hit) } ?: continue
            val raw = File(app.cacheDir, "live-roh")
            val song = File(app.cacheDir, "live.m4a")
            step("Herunterladen") { runBlocking { http.download(url, raw) {} }; "${raw.length()} Bytes" } ?: continue
            step("Fertigstellen") {
                SongFile.write(app, raw, song, hit)
                TagReader(app).read(Track(song.toURI().toString(), song.name, "", "audio/mp4", song.length(), 0, null))
            }
        }
    }

    private fun <T> step(name: String, run: () -> T): T? {
        val result = runCatching(run)
        val value = result.getOrNull()
        val text = result.exceptionOrNull()?.let { "FEHLER $it" } ?: when (value) {
            is io.github.jxr1j.retroplayer.download.HitPage -> "${value.hits.size + value.albums.size} Treffer, weitere: ${value.more != null}, zuerst ${(value.hits + value.albums).take(2)}"
            is List<*> -> "${value.size} Titel, zuerst ${value.take(3)}"
            is String -> value.substringBefore('?').take(80)
            else -> value.toString()
        }
        Log.i("YouTubeLiveTest", "$name: $text", result.exceptionOrNull())
        instrumentation.sendStatus(0, Bundle().apply { putString("live", "$name: ${text.replace('\n', ' ').take(500)}") })
        return value
    }
}
