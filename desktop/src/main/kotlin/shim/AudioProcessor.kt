@file:Suppress("PackageDirectoryMismatch")

package androidx.media3.common.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Ein Glied der Audiokette, so weit Equalizer und Spektrum es brauchen. */
interface AudioProcessor {
    data class AudioFormat(val sampleRate: Int, val channelCount: Int, val encoding: Int)
    class StreamMetadata
    class UnhandledAudioFormatException(format: AudioFormat) : Exception("Unerwartet: $format")
}

abstract class BaseAudioProcessor : AudioProcessor {
    protected var inputAudioFormat = AudioProcessor.AudioFormat(0, 0, 0)
        private set
    private var buffer = ByteBuffer.allocateDirect(0)

    protected abstract fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat
    protected open fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) = Unit
    protected open fun onReset() = Unit
    abstract fun queueInput(inputBuffer: ByteBuffer)

    fun configure(format: AudioProcessor.AudioFormat) {
        inputAudioFormat = onConfigure(format)
        onFlush(AudioProcessor.StreamMetadata())
    }

    /** Schickt [input] durch dieses Glied. Das Ergebnis gilt bis zum nächsten Aufruf. */
    fun process(input: ByteBuffer): ByteBuffer {
        buffer.clear().flip()
        queueInput(input)
        return buffer
    }

    protected fun replaceOutputBuffer(size: Int): ByteBuffer {
        if (buffer.capacity() < size) buffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
        buffer.clear()
        return buffer
    }
}
