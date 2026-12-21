package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer

/**
 * Reicht den Ton unverändert durch und hält die letzten Sekunden davon als Mono-Signal bereit.
 * Steht am Ende der Audiokette. Das Spektrum zeigt deshalb genau das, was man hört.
 */
class SpectrumTap : BaseAudioProcessor() {
    private val ring = FloatArray(SIZE)

    /** Anzahl Samples, die bisher durchgegangen sind. Steigt immer weiter, auch über Titelgrenzen hinweg. */
    @Volatile var written = 0L
        private set

    @Volatile var sampleRate = 0
        private set

    /** So viele Samples liegen zwischen dieser Stelle und dem Lautsprecher im Puffer. */
    @Volatile var latency = 0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: StreamMetadata) {
        sampleRate = inputAudioFormat.sampleRate
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val channels = inputAudioFormat.channelCount
        val start = inputBuffer.position()
        val frames = size / (2 * channels)
        var position = written
        for (frame in 0 until frames) {
            var sum = 0
            for (channel in 0 until channels) sum += inputBuffer.getShort(start + (frame * channels + channel) * 2)
            ring[(position++ and MASK).toInt()] = sum / (32768f * channels)
        }
        written = position
        replaceOutputBuffer(size).put(inputBuffer).flip()
    }

    /** Kopiert die Samples vor der Stelle [end] nach [target]. `false`, wenn sie nicht (mehr) vorhanden sind. */
    fun read(end: Long, target: FloatArray): Boolean {
        val start = end - target.size
        if (start < 0 || end > written || start < written - SIZE + SAFETY) return false
        for (i in target.indices) target[i] = ring[((start + i) and MASK).toInt()]
        return true
    }

    private companion object {
        const val SIZE = 1 shl 18 // Bei 48 kHz gut fünf Sekunden.
        const val MASK = SIZE - 1L

        /** Abstand zum Schreiber, damit er die gelesene Stelle nicht gerade überschreibt. */
        const val SAFETY = 1 shl 14
    }
}
