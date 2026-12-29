package io.github.jxr1j.retroplayer.playback

import java.io.IOException
import java.nio.ByteBuffer
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.SourceDataLine

/** Wohin der Ton geht. Alle Zahlen sind Abtastwerte, für Stereo also Paare. */
interface Output {
    /** So viel passt gerade hinein, ohne zu warten. */
    val room: Int

    /** So viel ist geschrieben, aber noch nicht zu hören. */
    val pending: Int
    fun write(sound: ByteBuffer)
    fun start()
    fun stop()

    /** Verwirft, was noch nicht zu hören war. */
    fun flush()
    fun close()
}

/** Die Standard-Tonausgabe von Windows. */
class SpeakerOutput(rate: Int, channels: Int) : Output {
    private val frameSize = channels * 2
    private val line: SourceDataLine
    private var bytes = ByteArray(0)

    init {
        val format = AudioFormat(rate.toFloat(), 16, channels, true, java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.BIG_ENDIAN)
        try {
            line = AudioSystem.getLine(DataLine.Info(SourceDataLine::class.java, format)) as SourceDataLine
            // Kurz genug, dass Regler sofort wirken, lang genug, dass nichts aussetzt.
            line.open(format, rate / 4 * frameSize)
        } catch (e: LineUnavailableException) {
            throw IOException("Keine Tonausgabe", e)
        } catch (e: IllegalArgumentException) { // So meldet Java, dass es kein Ausgabegerät gibt.
            throw IOException("Keine Tonausgabe", e)
        }
    }

    override val room get() = line.available() / frameSize
    override val pending get() = (line.bufferSize - line.available()) / frameSize

    override fun write(sound: ByteBuffer) {
        val size = sound.remaining()
        if (bytes.size < size) bytes = ByteArray(size)
        sound.get(bytes, 0, size)
        line.write(bytes, 0, size)
    }

    override fun start() = line.start()
    override fun stop() = line.stop()
    override fun flush() = line.flush()
    override fun close() = line.close()
}
