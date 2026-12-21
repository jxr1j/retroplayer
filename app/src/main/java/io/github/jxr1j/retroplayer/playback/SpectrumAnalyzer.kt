package io.github.jxr1j.retroplayer.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/** Rechnet aus dem Ton im [tap] die Höhe der Balken. Pro Bild einmal [update] aufrufen. */
class SpectrumAnalyzer(private val tap: SpectrumTap, val bars: Int = 20) {
    /** Balkenhöhe, 0 bis 1. */
    val levels = FloatArray(bars)

    /** Die Striche über den Balken, die langsam nach unten fallen. */
    val peaks = FloatArray(bars)

    private val samples = FloatArray(WINDOW)
    private val real = FloatArray(WINDOW)
    private val imaginary = FloatArray(WINDOW)
    private val hann = FloatArray(WINDOW) { (0.5 - 0.5 * cos(2 * PI * it / (WINDOW - 1))).toFloat() }
    private val peakHold = FloatArray(bars)

    /** Geschätzte Stelle, die gerade aus dem Lautsprecher kommt. */
    private var playhead = 0.0

    /** `true`, solange sich noch etwas bewegt. */
    fun update(elapsedSeconds: Float, isPlaying: Boolean): Boolean {
        val hasSignal = isPlaying && advance(elapsedSeconds) && tap.read(playhead.toLong(), samples)
        if (hasSignal) transform()
        var moving = isPlaying
        for (bar in 0 until bars) {
            val target = if (hasSignal) height(bar) else 0f
            levels[bar] = maxOf(target, levels[bar] - FALL_PER_SECOND * elapsedSeconds).coerceIn(0f, 1f)
            if (levels[bar] >= peaks[bar]) {
                peaks[bar] = levels[bar]
                peakHold[bar] = PEAK_HOLD_SECONDS
            } else if (peakHold[bar] > 0) {
                peakHold[bar] -= elapsedSeconds
            } else {
                peaks[bar] = (peaks[bar] - PEAK_FALL_PER_SECOND * elapsedSeconds).coerceAtLeast(levels[bar])
            }
            if (levels[bar] > 0 || peaks[bar] > 0) moving = true
        }
        return moving
    }

    /**
     * Der Player liefert den Ton in Schüben in den Puffer. Die Anzeige läuft deshalb gleichmässig mit der Uhr
     * und wird nur sanft auf die gemessene Stelle nachgezogen.
     */
    private fun advance(elapsedSeconds: Float): Boolean {
        val rate = tap.sampleRate
        if (rate == 0) return false
        val measured = (tap.written - tap.latency).toDouble()
        playhead += elapsedSeconds * rate
        val error = measured - playhead
        playhead += if (abs(error) > rate * 0.5) error else error * 0.05
        return true
    }

    private fun transform() {
        for (i in 0 until WINDOW) {
            real[i] = samples[i] * hann[i]
            imaginary[i] = 0f
        }
        fft(real, imaginary)
    }

    private fun height(bar: Int): Float {
        val hertzPerBin = tap.sampleRate.toDouble() / WINDOW
        val from = (edge(bar) / hertzPerBin).toInt().coerceIn(1, WINDOW / 2 - 1)
        val to = (edge(bar + 1) / hertzPerBin).toInt().coerceIn(from + 1, WINDOW / 2)
        var strongest = 0f
        for (bin in from until to) strongest = maxOf(strongest, real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
        // Ein voll ausgesteuerter Sinus ergibt nach der Fensterung ein Viertel der Fensterlänge.
        val decibel = 10 * log10(strongest / (WINDOW / 4f).pow(2) + 1e-12f)
        // Musik wird nach oben hin leiser. Ohne Ausgleich blieben die rechten Balken immer unten.
        val tilt = bar.toFloat() / bars * TILT_DB
        return ((decibel + tilt + RANGE_DB) / RANGE_DB).coerceIn(0f, 1f)
    }

    /** Untere Grenze eines Balkens in Hertz. Alle Balken sind musikalisch gleich breit. */
    internal fun edge(bar: Int): Double = LOWEST_HZ * (HIGHEST_HZ / LOWEST_HZ).pow(bar.toDouble() / bars)

    internal companion object {
        const val WINDOW = 2048
        private const val LOWEST_HZ = 45.0
        private const val HIGHEST_HZ = 16_000.0
        private const val RANGE_DB = 54f
        private const val TILT_DB = 18f
        private const val FALL_PER_SECOND = 1.8f
        private const val PEAK_FALL_PER_SECOND = 0.45f
        private const val PEAK_HOLD_SECONDS = 0.5f

        /** Schnelle Fouriertransformation an Ort und Stelle. Die Länge muss eine Zweierpotenz sein. */
        fun fft(real: FloatArray, imaginary: FloatArray) {
            val n = real.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j or bit
                if (i < j) {
                    real[i] = real[j].also { real[j] = real[i] }
                    imaginary[i] = imaginary[j].also { imaginary[j] = imaginary[i] }
                }
            }
            var length = 2
            while (length <= n) {
                val angle = -2 * PI / length
                val stepReal = cos(angle).toFloat()
                val stepImaginary = sin(angle).toFloat()
                for (start in 0 until n step length) {
                    var wReal = 1f
                    var wImaginary = 0f
                    for (k in start until start + length / 2) {
                        val other = k + length / 2
                        val tReal = real[other] * wReal - imaginary[other] * wImaginary
                        val tImaginary = real[other] * wImaginary + imaginary[other] * wReal
                        real[other] = real[k] - tReal
                        imaginary[other] = imaginary[k] - tImaginary
                        real[k] += tReal
                        imaginary[k] += tImaginary
                        val next = wReal * stepReal - wImaginary * stepImaginary
                        wImaginary = wReal * stepImaginary + wImaginary * stepReal
                        wReal = next
                    }
                }
                length = length shl 1
            }
        }
    }
}
