package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundTest {
    private val rate = 44_100

    private fun sine(frequency: Double, seconds: Double = 1.0, amplitude: Double = 8_000.0): ShortArray =
        ShortArray((rate * seconds).toInt() * 2) { (amplitude * sin(2 * PI * frequency * (it / 2) / rate)).toInt().toShort() }

    private fun <T : BaseAudioProcessor> T.start() = apply {
        configure(AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
        flush(StreamMetadata.DEFAULT)
    }

    private fun BaseAudioProcessor.run(samples: ShortArray): ShortArray {
        val result = ArrayList<Short>(samples.size)
        for (part in samples.toList().chunked(4_096)) {
            val input = ByteBuffer.allocateDirect(part.size * 2).order(ByteOrder.nativeOrder())
            part.forEach(input::putShort)
            input.flip()
            queueInput(input)
            assertFalse(input.hasRemaining())
            val output = getOutput()
            while (output.hasRemaining()) result += output.getShort()
        }
        return result.toShortArray()
    }

    /** Lautstärkeänderung in Dezibel, nach dem Einschwingen. */
    private fun change(gains: List<Int>, frequency: Double, preamp: Int = 0, auto: Boolean = true): Double {
        val input = sine(frequency)
        val output = Equalizer().apply { curve = EqCurve(gains, preamp, auto) }.start().run(input)
        fun level(samples: ShortArray) = samples.drop(samples.size / 2).sumOf { it.toDouble() * it }
        return 10 * log10(level(output) / level(input))
    }

    @Test
    fun `neutraler Equalizer verändert kein einziges Bit`() {
        val input = sine(440.0)
        assertArrayEquals(input, Equalizer().start().run(input))
    }

    @Test
    fun `angehobener Bass ist gegenüber den Höhen lauter`() {
        val difference = change(EqPreset.BASS.gains, 60.0) - change(EqPreset.BASS.gains, 4_000.0)
        assertEquals(9.0, difference, 2.5)
    }

    @Test
    fun `einzelnes Band wirkt um den eingestellten Betrag`() {
        for ((band, frequency) in Equalizer.FREQUENCIES.withIndex()) {
            val gains = List(10) { if (it == band) -10 else 0 }
            assertEquals("$frequency Hz", -10.0, change(gains, frequency.toDouble()), 0.3)
            assertEquals("$frequency Hz weit daneben", 0.0, change(gains, if (frequency < 1_000) 9_000.0 else 80.0), 0.3)
        }
    }

    @Test
    fun `voll angehoben übersteuert nicht`() {
        for (frequency in listOf(31.0, 60.0, 700.0, 1_000.0, 12_000.0, 14_000.0)) for ((amplitude, preamp) in listOf(32_000.0 to 0, 8_000.0 to 12)) {
            val output = Equalizer().apply { curve = EqCurve(List(10) { 12 }, preamp) }.start().run(sine(frequency, amplitude = amplitude))
            val steady = output.drop(output.size / 2)
            assertTrue("$frequency Hz, Vorverstärker $preamp", steady.maxOf { abs(it.toInt()) } < 32_767)
        }
    }

    @Test
    fun `Vorverstärker und AUTO wirken wie angeschrieben`() {
        val flat = EqPreset.NORMAL.gains
        assertEquals(-6.0, change(flat, 440.0, preamp = -6), 0.1)
        assertEquals(6.0, change(flat, 440.0, preamp = 6), 0.1)
        val bass = List(10) { if (it == 0) 9 else 0 }
        assertEquals("AUTO aus: Das Band wird lauter", 9.0, change(bass, 60.0, auto = false), 0.3)
        assertEquals("AUTO ein: Das Band bleibt, der Rest wird leiser", 0.0, change(bass, 60.0), 0.3)
        assertEquals(-9.0, change(bass, 3_000.0), 0.3)
    }

    @Test
    fun `Umschalten während der Wiedergabe wirkt sofort und lässt sich zurücknehmen`() {
        val equalizer = Equalizer().start()
        val input = sine(1_000.0)
        equalizer.curve = EqCurve(List(10) { if (it == 4) -12 else 0 })
        assertTrue(equalizer.run(input).drop(40_000).maxOf { it.toInt() } < 2_500)
        equalizer.curve = EqCurve.NEUTRAL
        assertArrayEquals(input, equalizer.run(input))
    }

    @Test
    fun `Spektrum-Abgriff reicht den Ton unverändert durch`() {
        val input = sine(440.0)
        assertArrayEquals(input, SpectrumTap().start().run(input))
    }

    @Test
    fun `Spektrum schlägt beim richtigen Balken aus`() {
        for (frequency in listOf(100.0, 440.0, 1_000.0, 5_000.0, 12_000.0)) {
            val tap = SpectrumTap().start()
            tap.run(sine(frequency, amplitude = 30_000.0))
            val analyzer = SpectrumAnalyzer(tap)
            analyzer.update(0.016f, isPlaying = true)
            val loudest = analyzer.levels.indices.maxBy { analyzer.levels[it] }
            assertTrue("$frequency Hz bei Balken $loudest", frequency in analyzer.edge(loudest) * 0.8..analyzer.edge(loudest + 1) * 1.25)
            assertTrue("$frequency Hz: ${analyzer.levels[loudest]}", analyzer.levels[loudest] > 0.9f)
        }
    }

    @Test
    fun `Balken fallen bei Pause auf null und kommen zur Ruhe`() {
        val tap = SpectrumTap().start()
        tap.run(sine(440.0))
        val analyzer = SpectrumAnalyzer(tap)
        assertTrue(analyzer.update(0.016f, isPlaying = true))
        var frames = 0
        while (analyzer.update(0.016f, isPlaying = false)) assertTrue(frames++ < 1_000)
        assertTrue(analyzer.levels.all { it == 0f } && analyzer.peaks.all { it == 0f })
    }

    @Test
    fun `Spektrum zeigt das Gehörte und nicht das Vorausberechnete`() {
        val tap = SpectrumTap().start()
        tap.run(sine(200.0))
        tap.run(sine(6_000.0, seconds = 0.5))
        tap.latency = rate / 2 // Eine halbe Sekunde Puffer: Zu hören sind noch die 200 Hz.
        val analyzer = SpectrumAnalyzer(tap)
        analyzer.update(0.016f, isPlaying = true)
        val loudest = analyzer.levels.indices.maxBy { analyzer.levels[it] }
        assertTrue("${analyzer.edge(loudest)}", analyzer.edge(loudest) < 300)
    }
}
