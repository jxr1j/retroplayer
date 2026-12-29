package io.github.jxr1j.retroplayer

import io.github.jxr1j.retroplayer.playback.Output
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList

/** Die Tondateien der Android-Tests: je 1,5 Sekunden eines 440-Hz-Tons. */
fun sample(name: String) = File(checkNotNull(Thread.currentThread().contextClassLoader.getResource(name)) { name }.toURI())

fun waitUntil(what: String, seconds: Int = 10, condition: () -> Boolean) {
    val end = System.nanoTime() + seconds * 1_000_000_000L
    while (!condition()) {
        check(System.nanoTime() < end) { "Nicht eingetreten: $what" }
        Thread.sleep(2)
    }
}

/** Tonausgabe ohne Lautsprecher. Sie merkt sich, was zu hören gewesen wäre, und läuft [pace]-mal so schnell wie echt. */
class FakeOutput(val rate: Int, val channels: Int, private val pace: Int) : Output {
    private val heard = ByteArrayOutputStream()
    private var buffer = ByteArray(0)
    private var running = false
    private var last = 0L
    private val capacity = rate / 4

    @Synchronized
    private fun play() {
        val now = System.nanoTime()
        val frames = ((now - last) * rate * pace / 1_000_000_000L).toInt()
        if (!running) { last = now; return }
        if (frames == 0) return
        last = now
        val size = minOf(buffer.size, frames * channels * 2)
        heard.write(buffer, 0, size)
        buffer = buffer.copyOfRange(size, buffer.size)
    }

    override val room: Int @Synchronized get() { play(); return capacity - buffer.size / channels / 2 }
    override val pending: Int @Synchronized get() { play(); return buffer.size / channels / 2 }

    @Synchronized
    override fun write(sound: ByteBuffer) {
        check(sound.remaining() / channels / 2 <= capacity - buffer.size / channels / 2) { "Mehr als Platz hat" }
        buffer += ByteArray(sound.remaining()).also(sound::get)
    }

    @Synchronized override fun start() { play(); running = true }
    @Synchronized override fun stop() { play(); running = false }
    @Synchronized override fun flush() { buffer = ByteArray(0) }
    override fun close() = Unit

    /** Der linke Kanal dessen, was zu hören war. */
    @Synchronized
    fun left(): ShortArray {
        val all = ByteBuffer.wrap(heard.toByteArray()).order(ByteOrder.nativeOrder()).asShortBuffer()
        return ShortArray(all.remaining() / channels) { all.get(it * channels) }
    }
}

class FakeSpeaker(private val pace: Int = 20) {
    val outputs = CopyOnWriteArrayList<FakeOutput>()
    fun open(rate: Int, channels: Int): Output = FakeOutput(rate, channels, pace).also(outputs::add)
    fun left(): ShortArray = outputs.fold(ShortArray(0)) { all, output -> all + output.left() }
}

/** Tonhöhe aus den Nulldurchgängen, ohne Anfang und Ende. */
fun ShortArray.frequency(rate: Int): Double {
    val from = size / 5
    val to = size * 4 / 5
    val crossings = (from + 1 until to).filter { this[it - 1] < 0 && this[it] >= 0 }
    return (crossings.size - 1) * rate.toDouble() / (crossings.last() - crossings.first())
}
