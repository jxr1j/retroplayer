package io.github.jxr1j.retroplayer.ui

import androidx.media3.common.Player
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.JsonFile
import io.github.jxr1j.retroplayer.library.LibraryIndex
import io.github.jxr1j.retroplayer.library.TagReader
import io.github.jxr1j.retroplayer.playback.EngineState
import io.github.jxr1j.retroplayer.playback.Output
import io.github.jxr1j.retroplayer.playback.PlayerEngine
import io.github.jxr1j.retroplayer.playback.QueueEntry
import io.github.jxr1j.retroplayer.playback.QueueStore
import io.github.jxr1j.retroplayer.playback.SpeakerOutput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Verbindet die Oberfläche mit dem [PlayerEngine]. Dieselben Namen wie in der Android-App. */
class PlayerViewModel(private val app: App, newOutput: (Int, Int) -> Output = ::SpeakerOutput) {
    private val scope = app.scope
    private val mutableUi = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = mutableUi.asStateFlow()

    /** Getrennt vom Rest, weil sie sich ständig ändert. */
    private val mutablePosition = MutableStateFlow(0L)
    val position: StateFlow<Long> = mutablePosition.asStateFlow()

    private val mutableMessage = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = mutableMessage.asStateFlow()
    private var messageTimer: Job? = null
    private val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    val index: StateFlow<LibraryIndex> = app.library.state.map { it.folders }.distinctUntilChanged().conflate()
        .map { LibraryIndex(it) }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), LibraryIndex(emptyList()))

    @Serializable
    private data class Sound(val volume: Int = MAX_VOLUME)

    private val soundFile = JsonFile(File(app.storage, "sound.json"), Sound.serializer())
    private val store = QueueStore(app.storage)

    /** Ein einziger Schreiber, damit Liste und Stelle in der richtigen Reihenfolge auf der Platte landen. */
    private val writer = Dispatchers.IO.limitedParallelism(1)

    private val engineState = MutableStateFlow(EngineState())
    private val engine: PlayerEngine = PlayerEngine(app.spectrum, newOutput, { messages.tryEmit(it) }, ::changed)

    init {
        val volume = (soundFile.read() ?: Sound()).volume.coerceIn(0, MAX_VOLUME)
        engine.volume = volume / MAX_VOLUME.toFloat()
        mutableUi.value = PlayerUi(volume = volume, maxVolume = MAX_VOLUME)
        val settings = app.settings.state.value
        engine.setShuffle(settings.shuffle)
        engine.setRepeatMode(settings.repeatMode)
        store.load()?.let { engine.load(it.entries, it.index, it.positionMs) }
        scope.launch { app.settings.state.collect(engine::apply) }
        scope.launch { messages.collect(::say) }
        scope.launch {
            var old = EngineState()
            engineState.collect {
                show(it)
                if (it.entries !== old.entries) withContext(writer) { store.saveEntries(it.entries) }
                if (it.entries !== old.entries || it.index != old.index || it.playing != old.playing) savePlace()
                old = it
            }
        }
        scope.launch {
            while (true) {
                delay(100.milliseconds)
                showPosition()
            }
        }
        scope.launch {
            while (true) {
                delay(10.seconds)
                if (ui.value.isPlaying) savePlace()
            }
        }
    }

    private fun changed() {
        // Beim allerersten Aufruf gibt es «engine» noch nicht, dann hat sich auch nichts geändert.
        @Suppress("SENSELESS_COMPARISON")
        if (engine != null) engineState.value = engine.state
    }

    private fun show(state: EngineState) {
        val entry = state.entries.getOrNull(state.index)
        val info = state.info
        val size = entry?.size ?: 0
        val duration = info?.durationMs?.takeIf { it > 0 } ?: entry?.durationMs ?: 0
        mutableUi.value = PlayerUi(
            uri = entry?.uri, title = entry?.title, artist = entry?.artist, isPlaying = state.playing, durationMs = duration,
            bitrate = info?.bitrate?.takeIf { it > 0 } ?: if (info != null && size > 0 && duration > 0) (size * 8_000 / duration).toInt() else 0,
            sampleRate = info?.sampleRate ?: 0, channels = info?.channels ?: 0, bits = info?.bits ?: 0, codec = info?.codec,
            queue = state.entries, index = state.index, shuffle = state.shuffle, repeatMode = state.repeatMode,
            volume = mutableUi.value.volume, maxVolume = MAX_VOLUME,
        )
        showPosition()
    }

    private fun showPosition() {
        mutablePosition.value = exactPosition()
    }

    private suspend fun savePlace() {
        val place = place() ?: return
        withContext(writer) { store.savePlace(place) }
    }

    private fun place(): QueueStore.Place? = engine.state.let { state ->
        state.entries.getOrNull(state.index)?.let { QueueStore.Place(state.index, exactPosition(), it.uri) }
    }

    /** Zeigt kurz eine Meldung auf dem Display. */
    fun say(text: String) {
        mutableMessage.value = text
        messageTimer?.cancel()
        messageTimer = scope.launch {
            delay(4.seconds)
            mutableMessage.value = null
        }
    }

    /** Ersetzt die Warteschlange. Ohne [start] geht es vorn los, bei Zufall irgendwo. */
    fun play(entries: List<QueueEntry>, start: Int? = null) {
        if (entries.isNotEmpty()) engine.play(entries, start)
    }

    fun playNext(entries: List<QueueEntry>) {
        if (entries.isEmpty()) return
        val state = engine.state
        val place = state.index + 1
        // Ganz hinten in der Liste kommen bei Zufall zuerst noch die übrigen Titel.
        val comesNext = !state.shuffle || place < state.entries.size
        engine.add(place, entries)
        say(if (comesNext) "Als nächstes: ${describe(entries)}" else "In der Warteschlange: ${describe(entries)}")
    }

    fun enqueue(entries: List<QueueEntry>) {
        if (entries.isEmpty()) return
        engine.add(engine.state.entries.size, entries)
        say("In der Warteschlange: ${describe(entries)}")
    }

    private var lastOpened = 0L

    /** Spielt Dateien aus dem Explorer («Öffnen mit»). Bei mehreren meldet Windows jede einzeln, sie gehören trotzdem zusammen. */
    fun open(files: List<File>) {
        scope.launch {
            val entries = withContext(Dispatchers.IO) { files.mapNotNull(TagReader::describe) }.map(QueueEntry::of)
            val now = System.nanoTime()
            val together = lastOpened != 0L && now - lastOpened < 2.seconds.inWholeNanoseconds
            when {
                entries.isEmpty() -> say("Diese Datei lässt sich nicht öffnen.")
                together -> enqueue(entries)
                else -> play(entries, 0)
            }
            lastOpened = now
        }
    }

    fun jumpTo(index: Int) = engine.jumpTo(index)
    fun removeFromQueue(rows: Set<Int>) = engine.remove(rows)
    fun moveInQueue(from: Int, to: Int) = engine.move(from, to)
    fun clearQueue() = engine.clear()
    fun resume() = engine.resume()

    /** Pausiert oder spielt weiter. */
    fun togglePause() = if (engine.state.playing) engine.pause() else engine.resume()

    /** Hält an und springt an den Anfang des Titels. */
    fun stopPlaying() {
        engine.pause()
        engine.seekTo(0)
    }

    fun setVolume(volume: Int) {
        val wanted = volume.coerceIn(0, MAX_VOLUME)
        engine.volume = wanted / MAX_VOLUME.toFloat()
        mutableUi.value = mutableUi.value.copy(volume = wanted)
    }

    fun next() = engine.next()
    fun previous() = engine.previous()
    fun seekTo(positionMs: Long) = engine.seekTo(positionMs)

    /** Die Stelle in diesem Moment, genauer als [position]. */
    fun exactPosition(): Long = engine.positionUs / 1_000

    fun toggleShuffle() {
        val on = !engine.state.shuffle
        engine.setShuffle(on)
        app.settings.update { it.copy(shuffle = on) }
    }

    fun cycleRepeat() {
        val mode = when (engine.state.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        engine.setRepeatMode(mode)
        app.settings.update { it.copy(repeatMode = mode) }
    }

    /** Sichert den letzten Stand und gibt die Tonausgabe frei. */
    fun close() {
        store.saveEntries(engine.state.entries)
        place()?.let(store::savePlace)
        soundFile.write(Sound(ui.value.volume))
        engine.close()
    }

    companion object {
        const val MAX_VOLUME = 100

        private fun describe(entries: List<QueueEntry>) = if (entries.size == 1) entries[0].title else LibraryIndex.titles(entries.size)
    }
}
