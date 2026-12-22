package io.github.jxr1j.retroplayer.ui

import androidx.media3.common.C
import androidx.media3.common.Format
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

@RunWith(AndroidJUnit4::class)
class TechnicalDataTest {
    private fun format(mime: String, encoding: Int = Format.NO_VALUE, container: String? = null) =
        Format.Builder().setSampleMimeType(mime).setContainerMimeType(container).setPcmEncoding(encoding).build()

    @Test
    fun `das Schild nennt das Format`() {
        val expected = mapOf(
            format("audio/mpeg") to "MP3", format("audio/mp4a-latm") to "AAC", format("audio/alac") to "ALAC", format("audio/flac") to "FLAC",
            format("audio/vorbis") to "OGG", format("audio/opus") to "OPUS", format("audio/ac3") to "AC3", format("audio/eac3") to "EAC3",
            format("audio/x-ms-wmav2") to "WMA", format("audio/raw", container = "audio/wav") to "WAV", format("audio/raw", container = "audio/aiff") to "AIFF",
        )
        for ((format, name) in expected) assertEquals(name, PlayerViewModel.codecOf(format))
        assertEquals(null, PlayerViewModel.codecOf(null))
    }

    @Test
    fun `die Bittiefe steht nur da wo sie bekannt ist`() {
        assertEquals(24, PlayerViewModel.bitsOf(format("audio/flac", C.ENCODING_PCM_24BIT)))
        assertEquals(16, PlayerViewModel.bitsOf(format("audio/raw", C.ENCODING_PCM_16BIT)))
        assertEquals("verlustbehaftet", 0, PlayerViewModel.bitsOf(format("audio/mpeg", C.ENCODING_PCM_16BIT)))
        assertEquals("unbekannt", 0, PlayerViewModel.bitsOf(format("audio/alac")))
    }
}
