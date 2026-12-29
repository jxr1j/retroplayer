package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.Sonic
import androidx.media3.exoplayer.source.ShuffleOrder
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock
import kotlin.math.roundToInt

/** Momentaufnahme des Players. */
data class EngineState(
    val entries: List<QueueEntry> = emptyList(),
    /** Stelle in der Warteschlange, `-1` ohne Titel. */
    val index: Int = -1,
    val playing: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** `null`, solange die Datei nicht gelesen ist. */
    val info: SourceInfo? = null,
)

/**
 * Spielt die Warteschlange. Ein eigener Thread liest die Datei und schickt den Ton durch Equalizer, Tempo und
 * Tonhöhe zur Ausgabe. Folgt ein Titel im gleichen Format, läuft der Ton ohne Unterbruch weiter.
 *
 * Alle Aufrufe sind von jedem Thread erlaubt und kehren sofort zurück.
 * @param onChange nach jeder Änderung von [state], aus irgendeinem Thread.
 * @param say Meldung für den Nutzer.
 */
class PlayerEngine(
    private val spectrum: SpectrumTap,
    private val newOutput: (rate: Int, channels: Int) -> Output = ::SpeakerOutput,
    private val say: (String) -> Unit,
    private val onChange: () -> Unit,
) {
    /** Ein Platz in der Warteschlange. Derselbe Titel kann mehrmals vorkommen, darum zählt das Objekt und nicht der Inhalt. */
    private class Slot(val entry: QueueEntry)
    private class Start(val slot: Slot, val positionUs: Long)

    private val lock = ReentrantLock()
    private val changed = lock.newCondition()

    // Alles hier nur mit «lock».
    private var slots = emptyList<Slot>()
    private var order: ShuffleOrder = QueueShuffleOrder.create(0)
    private var current: Slot? = null
    private var playing = false
    private var shuffle = false
    private var repeatMode = Player.REPEAT_MODE_OFF
    private var info: SourceInfo? = null
    private var request: Start? = null
    private var ended = false
    private var closed = false

    /** Was gerade gelesen wird. Das ist dem Gehörten um einen Augenblick voraus. */
    private var decoding: Slot? = null

    @Volatile private var settings = Settings()

    /** Stelle, die gerade zu hören ist. */
    @Volatile var positionUs = 0L
        private set

    /** Lautstärke von 0 bis 1. */
    @Volatile var volume = 1f

    @Volatile var state = EngineState()
        private set

    private val worker = Worker()
    private val thread = thread(name = "Wiedergabe", isDaemon = true, priority = Thread.MAX_PRIORITY) { worker.run() }

    fun load(entries: List<QueueEntry>, index: Int, positionMs: Long) = change {
        slots = entries.map(::Slot)
        order = QueueShuffleOrder.create(slots.size, index)
        slots.getOrNull(index)?.let { startAt(it, positionMs * 1_000) }
    }

    /** Ersetzt die Warteschlange und spielt. Ohne [start] geht es vorn los, bei Zufall irgendwo. */
    fun play(entries: List<QueueEntry>, start: Int?) = change {
        slots = entries.map(::Slot)
        order = QueueShuffleOrder.create(slots.size, start ?: C.INDEX_UNSET)
        val first = start ?: if (shuffle) order.getFirstIndex() else 0
        slots.getOrNull(first)?.let {
            startAt(it, 0)
            playing = true
        }
    }

    fun add(place: Int, entries: List<QueueEntry>) = change {
        val at = place.coerceIn(0, slots.size)
        slots = slots.take(at) + entries.map(::Slot) + slots.drop(at)
        order = order.cloneAndInsert(at, entries.size)
        if (current == null) slots.firstOrNull()?.let { startAt(it, 0) }
    }

    fun move(from: Int, to: Int) = change {
        if (from !in slots.indices || to !in slots.indices) return@change
        slots = slots.toMutableList().apply { add(to, removeAt(from)) }
        order = order.cloneAndMove(from, from + 1, to)
    }

    fun remove(rows: Set<Int>) = change {
        val gone = rows.filter { it in slots.indices }.sortedDescending()
        val leaving = gone.map { slots[it] }.toSet()
        val here = current
        // Verschwindet der laufende Titel, geht es mit dem nächsten danach weiter.
        val follower = if (here in leaving) slots.drop(slots.indexOf(here) + 1).firstOrNull { it !in leaving } else null
        for (row in gone) order = order.cloneAndRemove(row, row + 1)
        slots = slots.filter { it !in leaving }
        when {
            here !in leaving -> if (decoding in leaving && here != null) startAt(here, positionUs)
            follower != null -> startAt(follower, 0)
            else -> {
                playing = false
                current = null
                slots.firstOrNull()?.let { startAt(it, 0) } ?: nothing()
            }
        }
    }

    fun clear() = change {
        slots = emptyList()
        order = order.cloneAndClear()
        playing = false
        nothing()
    }

    private fun nothing() {
        current = null
        decoding = null
        info = null
        request = null
        positionUs = 0
    }

    fun jumpTo(index: Int) = change {
        slots.getOrNull(index)?.let {
            startAt(it, 0)
            playing = true
        }
    }

    fun resume() = change {
        // Am Ende der Liste geht es von vorn los.
        if (ended) slots.getOrNull(if (shuffle) order.getFirstIndex() else 0)?.let { startAt(it, 0) }
        // Liess sich der Titel vorhin nicht lesen, lohnt sich ein neuer Versuch. Vielleicht ist das Laufwerk jetzt da.
        else if (info == null) current?.let { startAt(it, positionUs) }
        playing = current != null
    }

    fun pause() = change { playing = false }

    fun seekTo(positionMs: Long) = change { current?.let { startAt(it, positionMs * 1_000) } }

    fun next() = change { current?.let { after(it, repeatOne = false) }?.let { startAt(it, 0) } }

    /** Springt an den Anfang des Titels, oder zum vorherigen, wenn er gerade erst begonnen hat. */
    fun previous() = change {
        val here = current ?: return@change
        val index = slots.indexOf(here)
        var before = if (shuffle) order.getPreviousIndex(index) else index - 1
        if (before < 0 && repeatMode == Player.REPEAT_MODE_ALL) before = if (shuffle) order.getLastIndex() else slots.lastIndex
        val target = if (positionUs > BACK_TO_START_US) null else slots.getOrNull(before)
        startAt(target ?: here, 0)
    }

    fun setShuffle(on: Boolean) = change {
        // Beim Einschalten kommen nach dem laufenden Titel alle anderen, nicht nur ein zufälliger Rest.
        if (on && !shuffle) order = QueueShuffleOrder.create(slots.size, slots.indexOf(current))
        shuffle = on
    }

    fun setRepeatMode(mode: Int) = change { repeatMode = mode }

    /** Tempo, Tonhöhe, Equalizer und Schleife. */
    fun apply(settings: Settings) = change {
        val old = this.settings.audibleLoop(current?.entry?.uri)
        this.settings = settings
        val loop = settings.audibleLoop(current?.entry?.uri)
        // Wer das Ende gerade erst setzt, hört sonst noch, was schon unterwegs zum Lautsprecher ist.
        if (loop != null && loop != old && positionUs + AHEAD_US >= loop.endMs!! * 1_000) current?.let { startAt(it, loop.startMs * 1_000) }
    }

    fun close() {
        change { closed = true }
        thread.join(2_000)
    }

    /** Der Titel nach [slot], oder `null` am Ende der Liste. */
    private fun after(slot: Slot, repeatOne: Boolean): Slot? {
        if (repeatOne && repeatMode == Player.REPEAT_MODE_ONE) return slot.takeIf { it in slots }
        val index = slots.indexOf(slot)
        if (index < 0) return null
        val next = if (shuffle) order.getNextIndex(index) else index + 1
        return slots.getOrNull(next) ?: if (repeatMode == Player.REPEAT_MODE_ALL) slots.getOrNull(if (shuffle) order.getFirstIndex() else 0) else null
    }

    private fun startAt(slot: Slot, positionUs: Long) {
        if (slot !== current) info = null
        current = slot
        decoding = slot
        ended = false
        this.positionUs = positionUs.coerceAtLeast(0)
        request = Start(slot, this.positionUs)
    }

    private fun change(action: () -> Unit) {
        lock.withLock {
            action()
            publish()
            changed.signalAll()
        }
        onChange()
    }

    private fun publish() {
        val old = state.entries
        val entries = if (old.size == slots.size && slots.indices.all { slots[it].entry === old[it] }) old else slots.map { it.entry }
        state = EngineState(entries, slots.indexOf(current), playing, shuffle, repeatMode, info)
    }

    /** Alles, was nur der Wiedergabe-Thread anfasst. */
    private inner class Worker {
        private var source: AudioSource? = null
        private var slot: Slot? = null
        private var output: Output? = null
        private var rate = 0
        private var channels = 0
        private var running = false

        private val equalizer = Equalizer()
        private var sonic: Sonic? = null
        private var parameters = PlaybackParameters(1f)
        private var gain = 1f

        /** Gelesener, aber noch nicht verarbeiteter Ton. */
        private var raw: ByteBuffer? = null

        /** Fertiger Ton, der noch nicht in die Ausgabe passte. */
        private var ready = ByteBuffer.allocateDirect(1 shl 16).order(ByteOrder.nativeOrder()).limit(0)

        /** Welche Stelle welches Titels an der Ausgabe-Stelle [at] beginnt. */
        private inner class Mark(val at: Long, val slot: Slot, val info: SourceInfo, val positionUs: Long, val speed: Float)
        private val marks = ArrayDeque<Mark>()
        private var written = 0L
        private var finishing = false
        private var failures = 0
        private var lastHeard = -1L
        private var lastMoved = 0L

        fun run() {
            try {
                while (true) {
                    var stopNow = false
                    val start = lock.withLock {
                        while (!closed && request == null && !playing) {
                            if (running) { stopNow = true; break }
                            changed.await()
                        }
                        if (closed) return
                        request.also { request = null }
                    }
                    if (stopNow) setRunning(false)
                    if (start != null) begin(start) else if (!stopNow) step()
                }
            } finally {
                source?.close()
                output?.close()
            }
        }

        private fun setRunning(on: Boolean) {
            if (running == on) return
            running = on
            lastMoved = System.nanoTime()
            output?.run { if (on) start() else stop() }
        }

        private fun begin(start: Start) {
            output?.flush()
            // Nach einem Sprung beginnt die Ausgabe erst wieder, wenn neuer Ton da ist.
            setRunning(false)
            marks.clear()
            ready.limit(0)
            raw = null
            sonic = null
            finishing = false
            try {
                if (slot !== start.slot || source == null) open(start.slot)
                if (start.positionUs > 0 || source!!.positionUs > 0) source!!.seek(start.positionUs)
                val info = source!!.info
                lock.withLock { if (current === start.slot) { this@PlayerEngine.info = info; publish() } }
                onChange()
            } catch (_: IOException) {
                skipBroken(start.slot)
            }
        }

        private fun open(next: Slot) {
            source?.close()
            source = null
            slot = next
            source = AudioSource(next.entry.uri)
        }

        /** Meldet den Titel und geht weiter. Ist gar nichts abspielbar, ist Schluss. */
        private fun skipBroken(broken: Slot) {
            source?.close()
            source = null
            failures++
            val title = broken.entry.title
            var onward = false
            change {
                if (request != null) return@change // Der Nutzer hat schon etwas anderes gewählt.
                val next = after(broken, repeatOne = false)?.takeIf { it !== broken && failures < slots.size }
                if (next != null && playing) {
                    startAt(next, 0)
                    onward = true
                } else playing = false
            }
            say(if (onward) "Nicht abspielbar, übersprungen: $title" else "Nicht abspielbar: $title")
            if (!onward) failures = 0
        }

        private fun step() {
            val source = source
            val slot = slot
            if (source == null || slot == null) return change { playing = false }
            if (output == null || (source.sampleRate != rate || source.channels != channels) && isSilent()) {
                if (!openOutput(source)) return
            }
            val output = output!!
            follow(output)
            if (ready.hasRemaining()) {
                val room = output.room
                if (room == 0) return pause()
                val part = ready.duplicate().order(ByteOrder.nativeOrder())
                val size = minOf(ready.remaining(), room * channels * 2)
                part.limit(part.position() + size)
                output.write(part)
                ready.position(ready.position() + size)
                written += size / (channels * 2)
                if (output.room < CHUNK || finishing) setRunning(true)
                return
            }
            if (finishing || source.sampleRate != rate || source.channels != channels) {
                // Den Rest zu Ende spielen, danach ist Schluss oder die Ausgabe wechselt das Format.
                setRunning(true)
                if (finishing && isSilent()) finished() else pause()
                return
            }
            if (output.room < CHUNK) {
                setRunning(true)
                return pause()
            }
            try {
                produce(source, slot)
            } catch (_: IOException) {
                skipBroken(slot)
            }
        }

        private fun pause() = Thread.sleep(4)

        private fun isSilent(): Boolean {
            val output = output ?: return true
            if (ready.hasRemaining()) return false
            // Falls eine Tonausgabe den letzten Rest nie als gespielt meldet.
            return output.pending == 0 || running && System.nanoTime() - lastMoved > 500_000_000L
        }

        private fun openOutput(source: AudioSource): Boolean {
            output?.close()
            output = null
            running = false
            rate = source.sampleRate
            channels = source.channels
            sonic = null
            val format = AudioFormat(rate, channels, C.ENCODING_PCM_16BIT)
            equalizer.configure(format)
            spectrum.configure(format)
            written = 0
            // Was schon verarbeitet war, gehörte zur alten Ausgabe und ist gespielt.
            marks.clear()
            lastHeard = -1
            return try {
                output = newOutput(rate, channels)
                true
            } catch (_: IOException) {
                change { playing = false }
                say("Windows meldet keine Tonausgabe. Sind Lautsprecher oder Kopfhörer angeschlossen?")
                false
            }
        }

        /** Verarbeitet das nächste Stück Ton. */
        private fun produce(source: AudioSource, slot: Slot) {
            val loop = settings.audibleLoop(slot.entry.uri)
            val loopEnd = loop?.endMs?.times(1_000)
            if (loopEnd != null && source.positionUs + 1_000_000L / rate > loopEnd) {
                source.seek(loop.startMs * 1_000)
                raw = null
            }
            val sound = raw?.takeIf { it.hasRemaining() } ?: source.read()
            if (sound == null) return nextTrack(slot)
            raw = sound
            failures = 0
            val frameSize = channels * 2
            var frames = minOf(sound.remaining() / frameSize, CHUNK)
            if (loopEnd != null) frames = frames.coerceAtMost((((loopEnd - source.positionUs) * rate + 500_000) / 1_000_000).toInt().coerceAtLeast(1))
            val piece = sound.slice(sound.position(), frames * frameSize).order(ByteOrder.nativeOrder())
            sound.position(sound.position() + frames * frameSize)

            val wanted = settings.playbackParameters()
            if (wanted != parameters) {
                finishSonic()
                parameters = wanted
            }
            marks += Mark(written + ready.remaining() / frameSize, slot, source.info, source.positionUs, parameters.speed)
            source.advance(frames)
            equalizer.curve = settings.audibleEqualizer()
            stretch(equalizer.process(piece))
        }

        private fun stretch(sound: ByteBuffer) {
            if (parameters.speed == 1f && parameters.pitch == 1f) return emit(sound)
            val sonic = sonic ?: Sonic(rate, channels, parameters.speed, parameters.pitch, rate, false).also { sonic = it }
            sonic.queueInput(sound)
            collect(sonic)
        }

        private fun finishSonic() {
            sonic?.let {
                it.queueEndOfStream()
                collect(it)
            }
            sonic = null
        }

        private fun collect(sonic: Sonic) {
            val size = sonic.outputSize
            if (size == 0) return
            val stretched = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
            sonic.getOutput(stretched)
            stretched.flip()
            emit(stretched)
        }

        /** Letzte Station vor der Ausgabe: Spektrum abgreifen, Lautstärke anwenden. */
        private fun emit(sound: ByteBuffer) {
            if (!sound.hasRemaining()) return
            val heard = spectrum.process(sound)
            // Gehör und Regler: Halber Weg soll etwa halb so laut klingen.
            val target = volume * volume
            if (gain != 1f || target != 1f) {
                val samples = heard.remaining() / 2
                val step = (target - gain) / samples
                for (i in 0 until samples) {
                    val at = heard.position() + i * 2
                    heard.putShort(at, (heard.getShort(at) * (gain + step * i)).roundToInt().toShort())
                }
                gain = target
            }
            val needed = ready.remaining() + heard.remaining()
            if (ready.capacity() < needed) ready = ByteBuffer.allocateDirect(needed * 2).order(ByteOrder.nativeOrder()).put(ready).flip()
            else ready.compact().flip()
            val end = ready.limit()
            ready.limit(end + heard.remaining())
            ready.put(end, heard, heard.position(), heard.remaining())
        }

        private fun nextTrack(finished: Slot) {
            val next = lock.withLock {
                if (request != null) return
                after(finished, repeatOne = true).also { decoding = it ?: finished }
            }
            if (next == null) {
                finishSonic()
                finishing = true
                return
            }
            if (next === finished) {
                source!!.seek(0)
                raw = null
                return
            }
            raw = null
            try {
                open(next)
                if (source!!.sampleRate != rate || source!!.channels != channels) finishSonic()
            } catch (_: IOException) {
                // Zuerst den laufenden Titel zu Ende hören.
                while (output!!.pending > 0 && lock.withLock { request == null && playing && !closed }) {
                    val before = output!!.pending
                    Thread.sleep(20)
                    if (output!!.pending == before) break
                }
                skipBroken(next)
            }
        }

        private fun finished() {
            setRunning(false)
            change {
                if (request != null) return@change
                playing = false
                ended = true
                info?.let { positionUs = it.durationMs * 1_000 }
            }
        }

        /** Hält fest, was gerade zu hören ist. */
        private fun follow(output: Output) {
            val pending = output.pending
            spectrum.latency = pending + ready.remaining() / (channels * 2)
            val heard = written - pending
            watch(heard, pending)
            while (marks.size > 1 && marks[1].at <= heard) marks.removeFirst()
            val mark = marks.firstOrNull() ?: return
            val limit = marks.getOrNull(1)?.takeIf { it.slot === mark.slot && it.positionUs >= mark.positionUs }?.positionUs ?: Long.MAX_VALUE
            val position = mark.positionUs + ((heard - mark.at).coerceAtLeast(0) * 1_000_000 / rate * mark.speed).toLong()
            var moved = false
            lock.withLock {
                if (request != null) return
                positionUs = position.coerceAtMost(limit)
                if (current !== mark.slot && mark.slot in slots || info !== mark.info) {
                    current = mark.slot
                    info = mark.info
                    publish()
                    moved = true
                }
            }
            if (moved) onChange()
        }

        /** Verschwindet die Tonausgabe, etwa ein Kopfhörer, bleibt sie stehen. Dann hilft nur eine neue. */
        private fun watch(heard: Long, pending: Int) {
            val now = System.nanoTime()
            if (heard != lastHeard || !running || pending == 0) {
                lastHeard = heard
                if (pending > 0 || !running) lastMoved = now
                return
            }
            if (now - lastMoved < STALLED_NS) return
            lastMoved = now
            output?.close()
            output = null
            running = false
            change { if (request == null) current?.let { startAt(it, positionUs) } }
        }
    }

    private companion object {
        /** So viele Töne werden aufs Mal verarbeitet, gut 20 Millisekunden. */
        const val CHUNK = 1024
        const val BACK_TO_START_US = 3_000_000L
        const val AHEAD_US = 300_000L
        const val STALLED_NS = 2_000_000_000L
    }
}
