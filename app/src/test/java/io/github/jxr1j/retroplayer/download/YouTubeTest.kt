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

    @Test fun `Albumtitel bekommen Nummer, Album und Interpret`() {
        val album = Album("a", "Nordwand", "Föhnsturm")
        val raw = listOf(
            YouTube.Entry("1", "Seilschaft", "Föhnsturm - Topic", 187), YouTube.Entry("2", "Föhnsturm - Gletschermilch", "FoehnsturmVEVO", 0),
            YouTube.Entry("1", "Seilschaft", "Föhnsturm - Topic", 187), YouTube.Entry("3", "Nachtzug", "", 60),
        )
        assertEquals(
            listOf(
                Hit("1", "Seilschaft", "Föhnsturm", "Föhnsturm", 187_000, album, 1), Hit("2", "Gletschermilch", "Föhnsturm", "FoehnsturmVEVO", 0, album, 2),
                Hit("3", "Nachtzug", "Föhnsturm", "", 60_000, album, 3),
            ),
            YouTube.tracksOf(album, raw),
        )
    }

    @Test fun `auf Samplern hat jeder Titel seinen eigenen Interpreten`() {
        val sampler = Album("a", "Hits 99", "Various Artists", various = true)
        val raw = listOf(YouTube.Entry("1", "Eins", "Blur - Topic", 1), YouTube.Entry("2", "Zwei", "Various Artists - Topic", 1), YouTube.Entry("3", "Drei", "Release - Topic", 1))
        assertEquals(listOf("Blur", "Various Artists", "Various Artists"), YouTube.tracksOf(sampler, raw).map { it.artist })
    }

    @Test fun `erkennt Links zu Videos und Playlists`() {
        val list = "PL0123456789abcdefghijklmnopqrstuv"
        val video = "dQw4w9WgXcQ"
        for ((text, link) in listOf(
            "https://www.youtube.com/playlist?list=$list" to YouTubeLink(list = list),
            "youtube.com/playlist?list=$list&si=x" to YouTubeLink(list = list),
            "https://music.youtube.com/playlist?list=OLAK5uy_abc-def" to YouTubeLink(list = "OLAK5uy_abc-def"),
            "https://music.youtube.com/browse/VL$list" to YouTubeLink(list = list),
            "https://m.youtube.com/watch?v=$video&t=10s" to YouTubeLink(video),
            "https://www.youtube.com/watch?app=desktop&v=$video&list=$list&index=2" to YouTubeLink(video, list),
            "Schau mal: https://youtu.be/$video?si=abc danke" to YouTubeLink(video),
            "https://youtu.be/$video?list=$list" to YouTubeLink(video, list),
            "https://www.youtube.com/shorts/$video" to YouTubeLink(video),
            "HTTPS://WWW.YOUTUBE.COM/live/$video?feature=share" to YouTubeLink(video),
            "https://www.youtube.com/watch?v=$video&list=RD$video&start_radio=1" to YouTubeLink(video, mix = true),
            "https://www.youtube.com/playlist?list=WL" to YouTubeLink(list = "WL"),
            "https://www.youtube.com/@kanal" to YouTubeLink(),
        )) assertEquals(text, link, YouTubeLink.find(text))
        for (text in listOf("youtube", "blur song 2", "notyoutube.com/watch?v=$video", "https://example.org/watch?v=$video", "")) assertNull(text, YouTubeLink.find(text))
    }

    @Test fun `eine Playlist mit einem Interpreten wird zum Album`() {
        val raw = listOf(
            YouTube.Entry("1", "Föhnsturm - Seilschaft", "Musikkanal", 187), YouTube.Entry("2", "Biwak - Live", "Föhnsturm - Topic", 0),
            YouTube.Entry("1", "Föhnsturm - Seilschaft", "Musikkanal", 187), YouTube.Entry("3", "Gipfel", "Föhnsturm", 60), YouTube.Entry("4", "Gast – Abstieg", "Musikkanal", 60),
        )
        val album = Album("u", "Nordwand", "Föhnsturm", playlist = true)
        val open = YouTube.playlistOf("u", "Föhnsturm - Nordwand", raw)
        assertEquals(album, open.album)
        assertEquals(
            listOf(
                Hit("1", "Seilschaft", "Föhnsturm", "Musikkanal", 187_000, album, 1), Hit("2", "Biwak - Live", "Föhnsturm", "Föhnsturm", 0, album, 2),
                Hit("3", "Gipfel", "Föhnsturm", "Föhnsturm", 60_000, album, 3), Hit("4", "Abstieg", "Gast", "Musikkanal", 60_000, album, 4),
            ),
            open.tracks,
        )
        assertEquals("Nordwand", YouTube.playlistOf("u", "Album - Nordwand", raw).album.title)
    }

    @Test fun `eine gemischte Playlist hat keinen Interpreten`() {
        val open = YouTube.playlistOf("u", "Zum Üben", listOf(YouTube.Entry("1", "Blur - Song 2", "x", 1), YouTube.Entry("2", "Oasis - Wonderwall", "x", 1)))
        assertEquals("", open.album.artist)
        assertEquals("Zum Üben", Downloads.folderName(open.tracks[0]))
        assertEquals(listOf("01 Blur - Song 2.m4a", "02 Oasis - Wonderwall.m4a"), open.tracks.map(Downloads::fileName))
        assertEquals(emptyList<Hit>(), YouTube.playlistOf("u", "", emptyList()).tracks)
        assertEquals("Playlist", YouTube.playlistOf("u", "", emptyList()).album.title)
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

    @Test fun `Albumtitel liegen in einem Ordner und sind der Reihe nach benannt`() {
        val album = Album("a", "Best of: 1/2", "AC/DC")
        fun hit(artist: String, number: Int) = Hit("u", "Was nun", artist, "", 0, album, number)
        assertEquals("AC DC - Best of 1 2", Downloads.folderName(hit("AC/DC", 1)))
        assertEquals("01 Was nun.m4a", Downloads.fileName(hit("AC/DC", 1)))
        assertEquals("112 Gast - Was nun.m4a", Downloads.fileName(hit("Gast", 112)))
        assertNull(Downloads.folderName(Hit("u", "Was nun", "AC/DC", "", 0)))
        assertEquals("Album", Downloads.folderName(Hit("u", "x", "", "", 0, Album("a", "???", ""), 1)))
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
