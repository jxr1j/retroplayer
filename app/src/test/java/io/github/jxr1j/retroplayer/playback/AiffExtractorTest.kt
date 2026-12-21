package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.C
import androidx.media3.common.ParserException
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.test.utils.FakeExtractorInput
import androidx.media3.test.utils.FakeExtractorOutput
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.EOFException
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AiffExtractorTest {
    private val frames = 66_150 // 1,5 Sekunden bei 44,1 kHz

    private fun resource(name: String) = checkNotNull(javaClass.classLoader).getResourceAsStream(name)!!.use { it.readBytes() }

    private fun input(data: ByteArray, ioErrors: Boolean = false) =
        FakeExtractorInput.Builder().setData(data).setSimulateIOErrors(ioErrors).setSimulatePartialReads(ioErrors).build()

    private fun sniff(input: FakeExtractorInput): Boolean {
        while (true) {
            input.resetPeekPosition()
            try {
                return AiffExtractor().sniff(input)
            } catch (_: FakeExtractorInput.SimulatedIOException) {
                continue
            } catch (_: EOFException) {
                return false // So behandelt auch Media3 Dateien, die kürzer sind als der Kopf.
            }
        }
    }

    private fun extract(data: ByteArray, ioErrors: Boolean = false): FakeExtractorOutput {
        val extractor = AiffExtractor()
        val input = input(data, ioErrors)
        assertTrue(sniff(input))
        input.resetPeekPosition()
        input.setPosition(0)
        val output = FakeExtractorOutput()
        extractor.init(output)
        val position = PositionHolder()
        while (true) {
            val result = try {
                extractor.read(input, position)
            } catch (_: FakeExtractorInput.SimulatedIOException) {
                continue
            }
            when (result) {
                Extractor.RESULT_END_OF_INPUT -> return output
                Extractor.RESULT_SEEK -> input.setPosition(position.position.toInt())
            }
        }
    }

    private fun pcm(output: FakeExtractorOutput): ByteArray =
        output.trackOutputs[0].let { track -> (0 until track.sampleCount).fold(ByteArray(0)) { all, i -> all + track.getSampleData(i) } }

    @Test
    fun `16 Bit samt Tags`() {
        val output = extract(resource("aiff16.aiff"))
        val format = output.trackOutputs[0].lastFormat!!
        assertEquals(C.ENCODING_PCM_16BIT_BIG_ENDIAN, format.pcmEncoding)
        assertEquals(44_100, format.sampleRate)
        assertEquals(2, format.channelCount)
        assertEquals(frames * 4, pcm(output).size)
        assertEquals(1_500_000L, output.seekMap!!.durationUs)
        val tags = format.metadata!!
        val title = (0 until tags.length()).map(tags::get).filterIsInstance<TextInformationFrame>().single { it.id == "TIT2" }
        assertEquals("Testton", title.values.single())
    }

    @Test
    fun `Audiodaten sind bis aufs Byte die der Datei`() {
        val file = resource("aiff16.aiff")
        val dataStart = String(file, Charsets.ISO_8859_1).indexOf("SSND") + 16
        assertTrue(file.copyOfRange(dataStart, dataStart + frames * 4).contentEquals(pcm(extract(file))))
    }

    @Test
    fun `24 Bit`() {
        val output = extract(resource("aiff24.aif"))
        assertEquals(C.ENCODING_PCM_24BIT_BIG_ENDIAN, output.trackOutputs[0].lastFormat!!.pcmEncoding)
        assertEquals(frames * 6, pcm(output).size)
    }

    @Test
    fun `AIFF-C mit umgekehrter Bytefolge`() {
        val output = extract(resource("aiff-sowt.aifc"))
        assertEquals(C.ENCODING_PCM_16BIT, output.trackOutputs[0].lastFormat!!.pcmEncoding)
        assertEquals(frames * 4, pcm(output).size)
    }

    @Test
    fun `stockendes Lesen ändert nichts`() {
        val file = resource("aiff16.aiff")
        assertTrue(pcm(extract(file)).contentEquals(pcm(extract(file, ioErrors = true))))
    }

    @Test
    fun `abgeschnittene Datei spielt bis zum Ende`() {
        val output = extract(resource("aiff-sowt.aifc").copyOf(100_001))
        val size = pcm(output).size
        assertTrue("$size", size in 99_000..100_000 && size % 4 == 0)
    }

    @Test
    fun `Datei ohne Audiodaten meldet einen Fehler`() {
        assertThrows(ParserException::class.java) { extract(resource("aiff16.aiff").copyOf(40)) }
    }

    @Test
    fun `komprimiertes AIFF-C meldet einen Fehler`() {
        val file = resource("aiff-sowt.aifc")
        val at = String(file, Charsets.ISO_8859_1).indexOf("sowt")
        ByteBuffer.wrap(file).position(at).let { (it as ByteBuffer).put("ima4".toByteArray()) }
        assertThrows(ParserException::class.java) { extract(file) }
    }

    @Test
    fun `andere Dateien werden nicht erkannt`() {
        assertFalse(sniff(input("RIFF1234WAVEfmt ".toByteArray())))
        assertFalse(sniff(input(byteArrayOf(1, 2, 3))))
    }
}
