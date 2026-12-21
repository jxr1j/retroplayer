package io.github.jxr1j.retroplayer.library

import io.github.jxr1j.retroplayer.library.AudioFormats.Kind.OTHER
import io.github.jxr1j.retroplayer.library.AudioFormats.Kind.PLAYABLE
import io.github.jxr1j.retroplayer.library.AudioFormats.Kind.UNSUPPORTED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFormatsTest {
    @Test
    fun `gewünschte Formate werden an der Endung erkannt`() {
        for (extension in listOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "aiff", "aif", "wma", "ac3", "MP3", "Flac")) {
            assertEquals(extension, PLAYABLE, AudioFormats.kindOf("Lied.$extension", "application/octet-stream"))
        }
    }

    @Test
    fun `APE und WavPack gelten als nicht unterstützt`() {
        assertEquals(UNSUPPORTED, AudioFormats.kindOf("Lied.ape", null))
        assertEquals(UNSUPPORTED, AudioFormats.kindOf("Lied.wv", "audio/x-wavpack"))
    }

    @Test
    fun `Begleitdateien werden übergangen`() {
        assertEquals(OTHER, AudioFormats.kindOf("cover.jpg", "image/jpeg"))
        assertEquals(OTHER, AudioFormats.kindOf("liste.m3u", "audio/x-mpegurl"))
        assertEquals(OTHER, AudioFormats.kindOf("._Lied.mp3", "audio/mpeg"))
        assertEquals(OTHER, AudioFormats.kindOf("README", null))
    }

    @Test
    fun `ohne Endung entscheidet der gemeldete Typ`() = assertEquals(PLAYABLE, AudioFormats.kindOf("Aufnahme", "audio/mpeg"))

    @Test
    fun `Titel ist der Dateiname ohne Endung`() {
        assertEquals("01 - St. Moritz", AudioFormats.titleOf("01 - St. Moritz.mp3"))
        assertEquals("Aufnahme", AudioFormats.titleOf("Aufnahme"))
        assertEquals(".mp3", AudioFormats.titleOf(".mp3"))
    }

    @Test
    fun `WMA wird an Endung oder Typ erkannt`() {
        assertTrue(AudioFormats.isWma("Lied.WMA", null))
        assertTrue(AudioFormats.isWma("Lied", "audio/x-ms-wma"))
        assertFalse(AudioFormats.isWma("Lied.mp3", "audio/mpeg"))
    }
}
