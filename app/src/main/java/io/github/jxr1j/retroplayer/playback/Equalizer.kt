package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Klangvoreinstellungen in Dezibel pro Frequenzband. */
enum class EqPreset(val label: String, val gains: List<Int>) {
    NORMAL("Normal", List(10) { 0 }),
    ROCK("Rock", listOf(5, 4, 3, 1, -1, -1, 1, 3, 4, 5)),
    POP("Pop", listOf(-1, 1, 3, 4, 3, 1, 0, -1, 1, 2)),
    BASS("Bass", listOf(8, 7, 5, 3, 1, 0, 0, 0, 0, 0)),
    KLASSIK("Klassik", listOf(3, 3, 2, 1, 0, 0, -1, 1, 3, 4)),
}

/**
 * Zehnband-Equalizer. Eigene Rechnung statt der Android-Klangeffekte, weil die je nach Gerät anders klingen.
 *
 * Sind alle Bänder auf 0, gehen die Daten Bit für Bit unverändert durch.
 */
class Equalizer : BaseAudioProcessor() {
    /** Gewünschte Verstärkung pro Band in Dezibel. Darf jederzeit von jedem Thread gesetzt werden. */
    @Volatile var gains: List<Int> = EqPreset.NORMAL.gains

    private var applied: List<Int>? = null
    private var filters: Array<Biquad> = emptyArray()
    private var preamp = 1.0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        val wanted = gains
        if (wanted !== applied) prepare(wanted)
        if (filters.isEmpty()) {
            output.put(inputBuffer)
        } else {
            val channels = inputAudioFormat.channelCount
            while (inputBuffer.remaining() >= channels * 2) {
                for (channel in 0 until channels) {
                    var sample = inputBuffer.getShort() * preamp
                    for (filter in filters) sample = filter.process(sample, channel)
                    output.putShort(sample.roundToInt().coerceIn(-32768, 32767).toShort())
                }
            }
        }
        output.flip()
    }

    override fun onFlush(streamMetadata: StreamMetadata) {
        applied = null
    }

    override fun onReset() {
        applied = null
        filters = emptyArray()
    }

    private fun prepare(wanted: List<Int>) {
        applied = wanted
        val rate = inputAudioFormat.sampleRate
        filters = design(wanted, rate, inputAudioFormat.channelCount)
        // Vorher so weit absenken, wie der Equalizer höchstens anhebt. So übersteuert er nie.
        preamp = 10.0.pow(-peakGainDb(filters, rate) / 20)
    }

    /** Ein einzelnes Filter für eine Frequenz, nach den bekannten Formeln von Robert Bristow-Johnson. */
    internal class Biquad(frequency: Double, gainDb: Int, sampleRate: Int, channels: Int) {
        private val b0: Double
        private val b1: Double
        private val b2: Double
        private val a1: Double
        private val a2: Double
        private val z1 = DoubleArray(channels)
        private val z2 = DoubleArray(channels)

        init {
            val amplitude = 10.0.pow(gainDb / 40.0)
            val omega = 2 * PI * frequency / sampleRate
            val alpha = sin(omega) / (2 * BAND_Q)
            val a0 = 1 + alpha / amplitude
            b0 = (1 + alpha * amplitude) / a0
            b1 = -2 * cos(omega) / a0
            b2 = (1 - alpha * amplitude) / a0
            a1 = b1
            a2 = (1 - alpha / amplitude) / a0
        }

        fun process(input: Double, channel: Int): Double {
            val output = b0 * input + z1[channel]
            z1[channel] = b1 * input - a1 * output + z2[channel]
            z2[channel] = b2 * input - a2 * output
            return output
        }

        fun gainDbAt(frequency: Double, sampleRate: Int): Double {
            val w = 2 * PI * frequency / sampleRate
            fun power(c0: Double, c1: Double, c2: Double): Double {
                val re = c0 + c1 * cos(w) + c2 * cos(2 * w)
                val im = c1 * sin(w) + c2 * sin(2 * w)
                return re * re + im * im
            }
            return 10 * log10(power(b0, b1, b2) / power(1.0, a1, a2))
        }
    }

    companion object {
        /** Mitte jedes Bandes in Hertz, jeweils eine Oktave auseinander. */
        val FREQUENCIES = listOf(31, 62, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000)
        const val MAX_GAIN_DB = 12
        private const val BAND_Q = 1.41

        internal fun design(gains: List<Int>, sampleRate: Int, channels: Int): Array<Biquad> =
            FREQUENCIES.zip(gains)
                .filter { (frequency, gain) -> gain != 0 && frequency < sampleRate * 0.45 }
                .map { (frequency, gain) -> Biquad(frequency.toDouble(), gain, sampleRate, channels) }
                .toTypedArray()

        internal fun peakGainDb(filters: Array<Biquad>, sampleRate: Int): Double {
            var peak = 0.0
            var frequency = 20.0
            while (frequency < sampleRate * 0.49) {
                peak = maxOf(peak, filters.sumOf { it.gainDbAt(frequency, sampleRate) })
                frequency *= 1.06
            }
            return peak
        }
    }
}
