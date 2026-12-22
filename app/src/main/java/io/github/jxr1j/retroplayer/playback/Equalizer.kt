package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tanh

/** Klangvoreinstellungen in Dezibel pro Frequenzband. */
enum class EqPreset(val label: String, val gains: List<Int>) {
    NORMAL("Normal", List(10) { 0 }),
    ROCK("Rock", listOf(5, 4, 2, -1, -1, 1, 3, 4, 3, 4)),
    POP("Pop", listOf(-1, 2, 4, 4, 2, 0, -1, 0, 1, 1)),
    BASS("Bass", listOf(8, 7, 4, 1, 0, 0, 0, 0, 0, 0)),
    KLASSIK("Klassik", listOf(3, 3, 2, 0, 0, 0, 1, 3, 2, 3)),
}

/**
 * Was der [Equalizer] tun soll: Verstärkung pro Band und [preamp] für alles zusammen, in Dezibel.
 * Mit [auto] gleicht er die Lautstärke aus, damit nichts übersteuert.
 */
data class EqCurve(val gains: List<Int>, val preamp: Int = 0, val auto: Boolean = true) {
    companion object {
        val NEUTRAL = EqCurve(EqPreset.NORMAL.gains)
    }
}

/**
 * Zehnband-Equalizer. Eigene Rechnung statt der Android-Klangeffekte, weil die je nach Gerät anders klingen.
 *
 * Sind alle Bänder auf 0, gehen die Daten Bit für Bit unverändert durch.
 */
class Equalizer : BaseAudioProcessor() {
    /** Gewünschte Einstellung. Darf jederzeit von jedem Thread gesetzt werden. */
    @Volatile var curve: EqCurve = EqCurve.NEUTRAL

    private var applied: EqCurve? = null
    private var filters: Array<Biquad> = emptyArray()
    private var volume = 1.0
    private var soft = false

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        val wanted = curve
        if (wanted !== applied) prepare(wanted)
        if (filters.isEmpty() && volume == 1.0) {
            output.put(inputBuffer)
        } else {
            val channels = inputAudioFormat.channelCount
            while (inputBuffer.remaining() >= channels * 2) {
                for (channel in 0 until channels) {
                    var sample = inputBuffer.getShort() * volume
                    for (filter in filters) sample = filter.process(sample, channel)
                    if (soft) sample = soften(sample)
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

    private fun prepare(wanted: EqCurve) {
        applied = wanted
        val rate = inputAudioFormat.sampleRate
        filters = design(wanted.gains, rate, inputAudioFormat.channelCount)
        // AUTO senkt so weit ab, wie der Equalizer höchstens anhebt. So übersteuert er nie.
        val headroom = if (wanted.auto) peakGainDb(filters, rate) else 0.0
        volume = 10.0.pow((wanted.preamp - headroom) / 20)
        soft = wanted.auto && wanted.preamp > 0
    }

    /** Ein einzelnes Filter für eine Frequenz, nach den bekannten Formeln von Robert Bristow-Johnson. */
    internal class Biquad(frequency: Double, octaves: Double, gainDb: Int, sampleRate: Int, channels: Int) {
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
            val alpha = sin(omega) * (2.0.pow(octaves) - 1) / (2 * 2.0.pow(octaves / 2))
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
        /** Mitte jedes Bandes in Hertz. */
        val FREQUENCIES = listOf(60, 170, 310, 600, 1_000, 3_000, 6_000, 12_000, 14_000, 16_000)

        /** Breite jedes Bandes in Oktaven, passend zum Abstand der Nachbarn. */
        private val OCTAVES = listOf(1.5, 1.2, 0.9, 0.85, 1.2, 1.3, 1.0, 0.6, 0.2, 0.4)
        const val MAX_GAIN_DB = 12

        /** Ab hier rundet die Begrenzung laute Spitzen ab, statt sie abzuschneiden. */
        private const val KNEE = 0.8 * 32_767

        internal fun soften(sample: Double): Double {
            val over = abs(sample) - KNEE
            return if (over <= 0) sample else sign(sample) * (KNEE + (32_767 - KNEE) * tanh(over / (32_767 - KNEE)))
        }

        internal fun design(gains: List<Int>, sampleRate: Int, channels: Int): Array<Biquad> =
            FREQUENCIES.indices
                .filter { gains[it] != 0 && FREQUENCIES[it] < sampleRate * 0.45 }
                .map { Biquad(FREQUENCIES[it].toDouble(), OCTAVES[it], gains[it], sampleRate, channels) }
                .toTypedArray()

        internal fun peakGainDb(filters: Array<Biquad>, sampleRate: Int): Double {
            var peak = 0.0
            var frequency = 20.0
            while (frequency < sampleRate * 0.49) {
                peak = maxOf(peak, filters.sumOf { it.gainDbAt(frequency, sampleRate) })
                frequency *= 1.02
            }
            return peak
        }
    }
}
