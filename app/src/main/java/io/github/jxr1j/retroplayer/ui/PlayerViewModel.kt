package io.github.jxr1j.retroplayer.ui

import android.app.Application
import android.content.ComponentName
import android.media.AudioManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.library.LibraryIndex
import io.github.jxr1j.retroplayer.library.TagReader
import io.github.jxr1j.retroplayer.library.Track
import io.github.jxr1j.retroplayer.playback.PlaybackService
import io.github.jxr1j.retroplayer.playback.QueueEntry
import java.util.concurrent.ExecutionException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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

data class PlayerUi(
    val uri: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val isPlaying: Boolean = false,
    /** `0`, solange die Länge nicht bekannt ist. */
    val durationMs: Long = 0,
    /** Bit pro Sekunde. Bei diesen drei Angaben heisst `0` unbekannt. */
    val bitrate: Int = 0,
    val sampleRate: Int = 0,
    val channels: Int = 0,
    /** Bit pro Abtastwert, nur bei Formaten ohne Verlust. */
    val bits: Int = 0,
    /** Kurzname des Formats, etwa «FLAC». */
    val codec: String? = null,
    val queue: List<QueueEntry> = emptyList(),
    /** Stelle in der Warteschlange, `-1` ohne Titel. */
    val index: Int = -1,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** Medienlautstärke des Handys in dessen Stufen. */
    val volume: Int = 0,
    val maxVolume: Int = 0,
) {
    val number: Int get() = index + 1
    val count: Int get() = queue.size
}

/** Fernbedienung für den [PlaybackService]. */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    /** Nur für Tests von aussen gesetzt. */
    internal val mutableUi = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = mutableUi.asStateFlow()

    /** Getrennt vom Rest, weil sie sich ständig ändert. */
    internal val mutablePosition = MutableStateFlow(0L)
    val position: StateFlow<Long> = mutablePosition.asStateFlow()

    private val mutableMessage = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = mutableMessage.asStateFlow()
    private var messageTimer: Job? = null

    val index: StateFlow<LibraryIndex> = app.library.state.map { it.folders }.distinctUntilChanged().conflate()
        .map { LibraryIndex(it) }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryIndex(emptyList()))

    private var connection: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    /** Was der Nutzer vor dem Verbinden wollte, etwa eine Datei aus der Dateien-App abspielen. */
    private val waiting = mutableListOf<MediaController.() -> Unit>()

    init {
        viewModelScope.launch {
            while (true) {
                delay(200.milliseconds)
                if (mutablePosition.subscriptionCount.value > 0) controller?.takeIf { it.isPlaying }?.let { showPosition(it) }
            }
        }
        viewModelScope.launch { app.skippedTracks.collect { say("Nicht abspielbar, übersprungen: $it") } }
    }

    /** Zeigt kurz eine Meldung auf dem Display. */
    fun say(text: String) {
        mutableMessage.value = text
        messageTimer?.cancel()
        messageTimer = viewModelScope.launch {
            delay(4.seconds)
            mutableMessage.value = null
        }
    }

    /** Bei jedem Anzeigen der App aufrufen. Verbindet neu, falls Android den Dienst inzwischen beendet hat. */
    fun connect() {
        if (connection != null) return
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).setListener(
            object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) = disconnect()
            },
        ).buildAsync()
        connection = future
        future.addListener(
            {
                if (connection !== future) return@addListener
                try {
                    val player = future.get()
                    player.addListener(
                        object : Player.Listener {
                            override fun onEvents(player: Player, events: Player.Events) = refresh(player, events.contains(Player.EVENT_TIMELINE_CHANGED))
                        },
                    )
                    controller = player
                    refresh(player, queueChanged = true)
                    waiting.toList().also { waiting.clear() }.forEach { player.it() }
                } catch (_: ExecutionException) {
                    connection = null
                }
            },
            ContextCompat.getMainExecutor(app),
        )
    }

    /** Ersetzt die Warteschlange. Ohne [start] geht es vorn los, bei Zufall irgendwo. */
    fun play(entries: List<QueueEntry>, start: Int? = null) = withController {
        if (entries.isEmpty()) return@withController
        val items = entries.map { it.toMediaItem() }
        if (start == null) setMediaItems(items, true) else setMediaItems(items, start, 0)
        prepare()
        play()
    }

    fun playNext(entries: List<QueueEntry>) = withController {
        if (entries.isEmpty()) return@withController
        val place = if (mediaItemCount == 0) 0 else currentMediaItemIndex + 1
        // Ganz hinten in der Liste kommen bei Zufall zuerst noch die übrigen Titel.
        val comesNext = !shuffleModeEnabled || place < mediaItemCount
        addMediaItems(place, entries.map { it.toMediaItem() })
        prepareIfIdle()
        say(if (comesNext) "Als nächstes: ${describe(entries)}" else "In der Warteschlange: ${describe(entries)}")
    }

    fun enqueue(entries: List<QueueEntry>) = withController {
        if (entries.isEmpty()) return@withController
        addMediaItems(entries.map { it.toMediaItem() })
        prepareIfIdle()
        say("In der Warteschlange: ${describe(entries)}")
    }

    /** Spielt eine Datei, die aus einer anderen App kommt («Öffnen mit»). */
    fun open(uri: Uri) {
        viewModelScope.launch {
            val entry = withContext(Dispatchers.IO) { describeFile(uri) }
            if (entry == null) say("Diese Datei lässt sich nicht öffnen.") else play(listOf(entry))
        }
    }

    private fun describeFile(uri: Uri): QueueEntry? = try {
        val resolver = app.contentResolver
        var name: String? = null
        var size = 0L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { row ->
            if (row.moveToFirst()) {
                name = row.getString(0)
                size = if (row.isNull(1)) 0 else row.getLong(1)
            }
        }
        val track = Track(uri.toString(), name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Audiodatei", mime = resolver.getType(uri), size = size)
        QueueEntry.of(track.copy(tags = TagReader(app).read(track)))
    } catch (_: Exception) {
        // Fremde Apps antworten auf solche Anfragen mit allen möglichen Fehlern.
        null
    }

    fun jumpTo(index: Int) = withController {
        seekTo(index, 0)
        prepareIfIdle()
        play()
    }

    /** Von hinten nach vorn, damit die übrigen Stellen gültig bleiben. */
    fun removeFromQueue(rows: Set<Int>) = withController { rows.sortedDescending().filter { it < mediaItemCount }.forEach(::removeMediaItem) }

    fun moveInQueue(from: Int, to: Int) = withController { moveMediaItem(from, to) }

    fun clearQueue() = withController {
        stop()
        clearMediaItems()
    }

    fun resume() = withController { startPlaying() }

    /** Pausiert oder spielt weiter. */
    fun togglePause() = withController { if (isPlaying) pause() else startPlaying() }

    /** Hält an und springt an den Anfang des Titels. */
    fun stopPlaying() = withController {
        pause()
        seekTo(0)
    }

    /** Direkt über Android: Über den MediaController lässt Media3 die Lautstärke des Handys nur lesen. */
    fun setVolume(volume: Int) = app.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)

    private fun MediaController.startPlaying() {
        // Nach einem Neustart oder Fehler ist der Player noch nicht bereit, am Ende der Liste geht es von vorn los.
        prepareIfIdle()
        if (playbackState == Player.STATE_ENDED) seekToDefaultPosition(currentTimeline.getFirstWindowIndex(shuffleModeEnabled).coerceAtLeast(0))
        play()
    }

    fun next() = withController { seekToNext() }

    /** Springt an den Anfang des Titels, oder zum vorherigen, wenn er gerade erst begonnen hat. */
    fun previous() = withController { seekToPrevious() }

    fun seekTo(positionMs: Long) = withController { seekTo(positionMs) }

    /** Die Stelle in diesem Moment, genauer als [position]. */
    fun exactPosition(): Long = controller?.currentPosition?.coerceAtLeast(0) ?: 0

    fun toggleShuffle() = withController { shuffleModeEnabled = !shuffleModeEnabled }

    fun cycleRepeat() = withController {
        repeatMode = when (repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    private fun withController(action: MediaController.() -> Unit) {
        val player = controller
        if (player != null) {
            player.action()
        } else {
            waiting += action
            connect()
        }
    }

    private fun MediaController.prepareIfIdle() {
        if (playbackState == Player.STATE_IDLE) prepare()
    }

    private fun refresh(player: Player, queueChanged: Boolean) {
        val old = mutableUi.value
        val queue = if (queueChanged) List(player.mediaItemCount, player::getMediaItemAt).mapNotNull(QueueEntry::of) else old.queue
        val item = player.currentMediaItem
        val duration = player.duration.takeIf { it != C.TIME_UNSET && item != null } ?: 0
        val format = playingFormat(player)
        mutableUi.value = PlayerUi(
            uri = item?.mediaId,
            title = item?.let { player.mediaMetadata.title?.toString() },
            artist = item?.let { player.mediaMetadata.artist?.toString() },
            isPlaying = player.isPlaying,
            durationMs = duration,
            bitrate = bitrateOf(format, item?.let(QueueEntry::of)?.size ?: 0, duration),
            sampleRate = format?.sampleRate?.coerceAtLeast(0) ?: 0,
            channels = format?.channelCount?.coerceAtLeast(0) ?: 0,
            bits = bitsOf(format),
            codec = codecOf(format),
            // Gleiche Liste, gleiches Objekt: So merkt die Oberfläche, dass sich nichts geändert hat.
            queue = if (queue == old.queue) old.queue else queue,
            index = if (item == null) -1 else player.currentMediaItemIndex,
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            volume = player.deviceVolume,
            maxVolume = player.deviceInfo.maxVolume,
        )
        showPosition(player)
    }

    private fun showPosition(player: Player) {
        mutablePosition.value = player.currentPosition.coerceAtLeast(0)
    }

    private fun playingFormat(player: Player): Format? =
        player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            ?.let { group -> (0 until group.length).firstOrNull(group::isTrackSelected)?.let(group::getTrackFormat) }

    private fun disconnect() {
        connection?.let(MediaController::releaseFuture)
        connection = null
        controller = null
        mutableUi.value = mutableUi.value.copy(isPlaying = false)
    }

    override fun onCleared() = disconnect()

    companion object {
        /** Viele Formate nennen keine Bitrate. Dann ergibt sie sich aus Dateigrösse und Dauer. */
        internal fun bitrateOf(format: Format?, size: Long, durationMs: Long): Int = when {
            format == null -> 0
            format.averageBitrate > 0 -> format.averageBitrate
            format.bitrate > 0 -> format.bitrate
            size > 0 && durationMs > 0 -> (size * 8_000 / durationMs).toInt()
            else -> 0
        }

        internal fun codecOf(format: Format?): String? {
            val mime = format?.sampleMimeType ?: return null
            return when (mime) {
                MimeTypes.AUDIO_RAW -> if (format.containerMimeType.orEmpty().endsWith("aiff")) "AIFF" else "WAV"
                MimeTypes.AUDIO_MPEG -> "MP3"
                MimeTypes.AUDIO_MPEG_L2 -> "MP2"
                MimeTypes.AUDIO_AAC -> "AAC"
                MimeTypes.AUDIO_VORBIS -> "OGG"
                MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "EAC3"
                else -> if ("wma" in mime) "WMA" else mime.substringAfter('/').removePrefix("x-").uppercase().take(5)
            }
        }

        internal fun bitsOf(format: Format?): Int = when (format?.sampleMimeType) {
            MimeTypes.AUDIO_RAW, MimeTypes.AUDIO_FLAC, MimeTypes.AUDIO_ALAC ->
                if (format.pcmEncoding == Format.NO_VALUE || format.pcmEncoding == C.ENCODING_INVALID) 0 else Util.getByteDepth(format.pcmEncoding) * 8
            else -> 0
        }

        private fun describe(entries: List<QueueEntry>) = if (entries.size == 1) entries[0].title else LibraryIndex.titles(entries.size)
    }
}
