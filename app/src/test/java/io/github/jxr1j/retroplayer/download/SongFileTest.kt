package io.github.jxr1j.retroplayer.download

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.MediaFormatUtil
import androidx.media3.inspector.MediaExtractorCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SongFileTest {
    @get:Rule val folder = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun resource(name: String) = File(folder.root, name).apply { writeBytes(SongFileTest::class.java.classLoader!!.getResource(name)!!.readBytes()) }

    /** Tonformat und alle Tonstücke mit ihrer Zeit. */
    private fun audioOf(file: File): Pair<String?, List<Pair<Long, List<Byte>>>> {
        val extractor = MediaExtractorCompat(context)
        extractor.setDataSource(file.path)
        val format = MediaFormatUtil.createFormatFromMediaFormat(extractor.getTrackFormat(0))
        extractor.selectTrack(0)
        val samples = buildList {
            while (extractor.sampleTrackIndex >= 0) {
                val bytes = ByteArray(extractor.sampleSize.toInt())
                extractor.readSampleData(ByteBuffer.wrap(bytes), 0)
                add(extractor.sampleTime to bytes.toList())
                extractor.advance()
            }
        }
        extractor.release()
        return format.sampleMimeType to samples
    }

    private fun check(name: String, mime: String) {
        val source = resource(name)
        // Unter «build», damit ffprobe die Datei zusätzlich prüfen kann.
        val target = File("build/songs").apply { mkdirs() }.resolve("$name.m4a")
        SongFile.write(context, source, target, Hit("u", "Süsser «Klang» — ünd 日本", "Zoë & Çelik", "", 0, Album("a", "Éclair", "Various Artists"), 7))
        val (originalMime, original) = audioOf(source)
        val (writtenMime, written) = audioOf(target)
        assertEquals(mime, originalMime)
        assertEquals(mime, writtenMime)
        assertTrue("${original.size} Stücke", original.size > 200)
        assertEquals(original.map { it.second }, written.map { it.second })
        original.zip(written).forEach { (a, b) -> assertEquals(a.first.toDouble(), b.first.toDouble(), 1_000.0) }
    }

    @Test fun `M4A von YouTube behält jeden Ton`() = check("youtube.m4a", MimeTypes.AUDIO_AAC)

    @Test fun `Opus von YouTube behält jeden Ton`() = check("youtube.webm", MimeTypes.AUDIO_OPUS)

    @Test fun `abgebrochene und fremde Dateien ergeben einen klaren Fehler`() {
        val whole = resource("youtube.m4a").readBytes()
        for (length in listOf(0, 20, 500)) {
            val broken = File(folder.root, "kaputt").apply { writeBytes(whole.copyOf(length)) }
            assertThrows("$length", IOException::class.java) { SongFile.write(context, broken, File(folder.root, "ziel"), Hit("u", "T", "I", "", 0)) }
        }
        val text = File(folder.root, "text").apply { writeText("<html>Kein Ton</html>".repeat(100)) }
        assertThrows(IOException::class.java) { SongFile.write(context, text, File(folder.root, "ziel"), Hit("u", "T", "I", "", 0)) }
    }
}
