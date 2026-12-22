package io.github.jxr1j.retroplayer.download

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ParsingException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod

class YouTubeTest {
    private fun hit(name: String, channel: String, kind: SearchKind, seconds: Long = 215) = YouTube.hitOf("u", name, channel, seconds, kind)

    @Test fun `Lieder behalten Titel und Interpret`() {
        assertEquals(Hit("u", "Song 2 - Live", "Blur", "Blur", 215_000), hit("Song 2 - Live", "Blur", SearchKind.SONGS))
        assertEquals("Blur", hit("Song 2", "Blur - Topic", SearchKind.SONGS).artist)
    }

    @Test fun `bei Videos steht der Interpret im Titel`() {
        val hit = hit("Zoë & Çelik – Éclair - Live", "Musikkanal", SearchKind.VIDEOS)
        assertEquals(listOf("Zoë & Çelik", "Éclair - Live", "Musikkanal"), listOf(hit.artist, hit.title, hit.channel))
        assertEquals("AC-DC Mix", hit("AC-DC Mix", "Kanal", SearchKind.VIDEOS).title)
        assertEquals("Kanal", hit("AC-DC Mix", "Kanal", SearchKind.VIDEOS).artist)
        assertEquals(0, hit("Ohne Länge", "Kanal", SearchKind.VIDEOS, seconds = -1).durationMs)
    }

    private fun stream(id: String, format: MediaFormat, bitrate: Int, type: AudioTrackType? = null, method: DeliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP) =
        AudioStream.Builder().setId(id).setContent("https://example.org/$id", true).setMediaFormat(format).setAverageBitrate(bitrate)
            .setAudioTrackType(type).setDeliveryMethod(method).build()

    @Test fun `nimmt die beste M4A-Spur im Original`() {
        val streams = listOf(
            stream("opus", MediaFormat.WEBMA_OPUS, 160), stream("klein", MediaFormat.M4A, 48), stream("gross", MediaFormat.M4A, 128),
            stream("dash", MediaFormat.M4A, 256, method = DeliveryMethod.DASH), stream("englisch", MediaFormat.M4A, 256, AudioTrackType.DUBBED),
        )
        assertEquals("gross", YouTube.bestOf(streams)?.id)
        assertEquals("opus", YouTube.bestOf(streams.filter { it.id in setOf("opus", "englisch", "dash") })?.id)
        assertEquals("englisch", YouTube.bestOf(streams.filter { it.id in setOf("englisch", "dash") })?.id)
        assertNull(YouTube.bestOf(streams.filter { it.id == "dash" }))
    }

    @Test fun `Fehler werden verständlich erklärt`() {
        assertTrue("privat" in YouTube.explain(PrivateContentException("x")))
        assertTrue("blockiert" in YouTube.explain(SignInConfirmNotBotException("x")))
        assertTrue("nicht mehr verfügbar" in YouTube.explain(ContentNotAvailableException("x")))
        assertTrue("Update" in YouTube.explain(ParsingException("x")))
        assertTrue("Update" in YouTube.explain(RejectedException(403)))
        assertTrue("online" in YouTube.explain(java.net.UnknownHostException("www.youtube.com")))
        assertTrue("abgebrochen" in YouTube.explain(IOException("reset")))
        assertEquals("Kein Platz", YouTube.explain(SaveException("Kein Platz")))
    }

    @Test fun `Dateinamen sind überall erlaubt`() {
        fun name(artist: String, title: String) = Downloads.fileName(Hit("u", title, artist, "", 0))
        assertEquals("AC DC - Was? nun.m4a".replace("?", ""), name("AC/DC", "Was? nun"))
        assertEquals("Titel.m4a", name("", "???"))
        assertEquals("Nur Titel.m4a", name(" ", "Nur Titel..."))
        val long = name("🎸".repeat(80), "x")
        assertTrue(long.encodeToByteArray().size <= 204)
        assertTrue(long.removeSuffix(".m4a").all { it.isSurrogate() } && long.removeSuffix(".m4a").length % 2 == 0)
    }
}
