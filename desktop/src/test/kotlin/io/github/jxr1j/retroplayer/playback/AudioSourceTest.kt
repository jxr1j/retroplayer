package io.github.jxr1j.retroplayer.playback

import io.github.jxr1j.retroplayer.frequency
import io.github.jxr1j.retroplayer.library.TagReader
import io.github.jxr1j.retroplayer.library.Track
import io.github.jxr1j.retroplayer.library.address
import io.github.jxr1j.retroplayer.sample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AudioSourceTest {
    @get:Rule val folder = TemporaryFolder()

    private val formats = mapOf(
        "mp3.mp3" to "MP3", "aac.m4a" to "AAC", "aac-adts.aac" to "AAC", "alac.m4a" to "ALAC", "flac.flac" to "FLAC", "vorbis.ogg" to "OGG", "opus.opus" to "OPUS",
        "wav16.wav" to "WAV", "wav24.wav" to "WAV", "aiff16.aiff" to "AIFF", "aiff24.aif" to "AIFF", "aiff-sowt.aifc" to "AIFF",
        "wma1.wma" to "WMA", "wma2.wma" to "WMA", "wavpack.wv" to "WV", "ac3.ac3" to "AC3", "eac3.eac3" to "EAC3",
    )

    private fun AudioSource.rest(): ShortArray {
        val left = ArrayList<Short>()
        while (true) {
            val sound = read() ?: break
            val frames = sound.remaining() / 2 / channels
            for (i in 0 until frames) left += sound.getShort(sound.position() + i * channels * 2)
            advance(frames)
        }
        return left.toShortArray()
    }

    @Test
    fun allFormatsSoundRight() {
        for ((name, codec) in formats) AudioSource(sample(name).path).use {
            val sound = it.rest()
            assertEquals(name, codec, it.info.codec)
            assertEquals("$name: Tonhöhe", 440.0, sound.frequency(it.sampleRate), 1.0)
            assertEquals("$name: Länge", 1.5, sound.size / it.sampleRate.toDouble(), 0.12)
            assertEquals("$name: angezeigte Länge", 1500.0, it.info.durationMs.toDouble(), 60.0)
            assertTrue("$name: Bitrate", it.info.bitrate > 10_000)
        }
    }

    @Test
    fun losslessFormatsKeepEverySample() {
        for (name in listOf("alac.m4a", "flac.flac", "wav16.wav", "aiff16.aiff", "wavpack.wv")) {
            AudioSource(sample(name).path).use { assertEquals(name, 66_150, it.rest().size); assertTrue(name, it.info.bits >= 16) }
        }
        AudioSource(sample("wav24.wav").path).use { assertEquals(24, it.info.bits) }
    }

    @Test
    fun seekLandsOnTheExactSample() {
        for (name in listOf("flac.flac", "wav16.wav", "alac.m4a", "mp3.mp3", "aac.m4a", "vorbis.ogg")) AudioSource(sample(name).path).use {
            val all = it.rest()
            it.seek(700_000)
            val late = it.rest()
            val from = all.size - late.size
            assertEquals("$name: Stelle", 0.7 * it.sampleRate, from.toDouble(), 2.0)
            // Der Anlauf muss lang genug sein, dass auch verlustbehaftete Formate gleich klingen. AAC rauscht dabei ein wenig zufällig.
            for (i in 0 until 5_000) assertEquals("$name bei $i", all[from + i].toDouble(), late[i].toDouble(), 20.0)
            it.seek(0)
            val again = it.rest()
            for (i in 0 until 5_000) assertEquals("$name: Anfang bei $i", all[i].toDouble(), again[i].toDouble(), 20.0)
        }
    }

    @Test
    fun brokenFilesReportAnError() {
        val text = folder.newFile("kaputt.mp3").apply { writeText("Das ist keine Musik. ".repeat(500)) }
        assertThrows(IOException::class.java) { AudioSource(text.path).use { while (it.read() != null) Unit } }
        assertThrows(IOException::class.java) { AudioSource(File(folder.root, "fehlt.mp3").path) }
        assertThrows(IOException::class.java) { AudioSource(folder.newFile("leer.flac").path) }
    }

    /** Eine Liste mit Adressen im Netz, die sich als Musik ausgibt, darf Yuamp nicht ins Internet locken. */
    @Test
    fun disguisedPlaylistsNeverReachTheNetwork() {
        java.net.ServerSocket(0).use { server ->
            server.soTimeout = 1_500
            val trap = folder.newFile("falle.mp3").apply { writeText("#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXTINF:5,\nhttp://127.0.0.1:${server.localPort}/a.ts\n#EXT-X-ENDLIST\n") }
            assertThrows(IOException::class.java) { AudioSource(trap.path).use { it.read() } }
            assertThrows(java.net.SocketTimeoutException::class.java) { server.accept() }
        }
    }

    @Test
    fun readsTagsAndNamesWithUmlauts() {
        val file = folder.newFile("Größe – Ünsinn 東京.flac").also { sample("flac.flac").copyTo(it, overwrite = true) }
        val tags = TagReader.read(Track(file.address, file.name))
        assertEquals("Testton", tags.title)
        assertEquals("Blechklang", tags.artist)
        assertEquals(1500, tags.durationMs)
    }
}
