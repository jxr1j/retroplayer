package io.github.jxr1j.retroplayer.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ControllerInfo
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.MainActivity
import io.github.jxr1j.retroplayer.R
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Spielt im Hintergrund weiter. Benachrichtigung, Sperrbildschirm und Kopfhörertasten übernimmt Media3. */
class PlaybackService : MediaSessionService() {
    private val scope = MainScope()

    /** Ein einziger Schreiber, damit Liste und Stelle in der richtigen Reihenfolge auf der Platte landen. */
    private val writer = CoroutineScope(scope.coroutineContext + Dispatchers.IO.limitedParallelism(1))
    private lateinit var store: QueueStore
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession

    override fun onCreate() {
        super.onCreate()
        store = QueueStore(filesDir)
        val app = application as App
        val sound = SoundChain(Equalizer(), app.spectrum)
        player = PlayerFactory.create(this, sound)
        player.shuffleOrder = QueueShuffleOrder.create(0)
        player.shuffleModeEnabled = app.settings.state.value.shuffle
        player.repeatMode = app.settings.state.value.repeatMode
        player.addListener(SkipBrokenTracks(player) { app.skippedTracks.tryEmit(it) })
        player.addListener(SaveQueue())
        player.addListener(SaveModes(app.settings))
        player.addListener(ShuffleFromHere())
        player.addAnalyticsListener(MeasureLatency(app.spectrum))
        val loops = LoopController(player)
        scope.launch {
            app.settings.state.collect { settings ->
                player.playbackParameters = settings.playbackParameters()
                sound.equalizer.curve = settings.audibleEqualizer()
                loops.apply(settings)
            }
        }
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        setMediaNotificationProvider(DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.ic_notification) })
        session = MediaSession.Builder(this, player).setSessionActivity(openApp).setCallback(Callback()).build()
        scope.launch {
            val saved = loadQueue()
            if (saved != null && player.mediaItemCount == 0) {
                player.setMediaItems(saved.mediaItems, saved.startIndex, saved.startPositionMs)
            }
        }
        scope.launch {
            while (true) {
                delay(10.seconds)
                if (player.isPlaying) savePlace()
            }
        }
    }

    override fun onGetSession(controllerInfo: ControllerInfo): MediaSession = session

    override fun onDestroy() {
        scope.cancel()
        currentPlace()?.let(store::savePlace)
        session.release()
        player.release()
        super.onDestroy()
    }

    private suspend fun loadQueue(): MediaItemsWithStartPosition? = withContext(Dispatchers.IO) {
        store.load()?.let { saved ->
            MediaItemsWithStartPosition(saved.entries.map(QueueEntry::toMediaItem), saved.index, saved.positionMs)
        }
    }

    private fun currentPlace(): QueueStore.Place? = player.currentMediaItem?.let {
        QueueStore.Place(player.currentMediaItemIndex, player.currentPosition, it.mediaId)
    }

    private fun savePlace() {
        val place = currentPlace() ?: return
        writer.launch { store.savePlace(place) }
    }

    private inner class SaveQueue : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
            val entries = List(player.mediaItemCount, player::getMediaItemAt).mapNotNull(MediaItem::toQueueEntry)
            writer.launch { store.saveEntries(entries) }
            savePlace()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = savePlace()

        override fun onIsPlayingChanged(isPlaying: Boolean) = savePlace()

        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) savePlace()
        }
    }

    private class SaveModes(private val settings: SettingsStore) : Player.Listener {
        override fun onShuffleModeEnabledChanged(enabled: Boolean) = settings.update { it.copy(shuffle = enabled) }

        override fun onRepeatModeChanged(mode: Int) = settings.update { it.copy(repeatMode = mode) }
    }

    /** Beim Einschalten von Zufall kommen nach dem laufenden Titel alle anderen, nicht nur ein zufälliger Rest. */
    private inner class ShuffleFromHere : Player.Listener {
        override fun onShuffleModeEnabledChanged(enabled: Boolean) {
            if (enabled) player.shuffleOrder = QueueShuffleOrder.create(player.mediaItemCount, player.currentMediaItemIndex)
        }
    }

    /** Merkt sich, wie viel Ton zwischen App und Lautsprecher im Puffer liegt, damit das Spektrum zum Gehörten passt. */
    private class MeasureLatency(private val spectrum: SpectrumTap) : AnalyticsListener {
        override fun onAudioTrackInitialized(eventTime: AnalyticsListener.EventTime, config: AudioSink.AudioTrackConfig) {
            val channels = Integer.bitCount(config.channelConfig).coerceAtLeast(1)
            spectrum.latency = config.bufferSize / (2 * channels)
        }
    }

    private inner class Callback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: ControllerInfo, mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> =
            // Nur die eigene Oberfläche darf Titel einreihen, sonst könnte jede App beliebige Dateien öffnen lassen.
            if (controller.packageName != packageName) Futures.immediateFailedFuture(UnsupportedOperationException())
            else Futures.immediateFuture(mediaItems.mapNotNull { it.toQueueEntry()?.toMediaItem() })

        /** Kopfhörertaste oder Wiedergabekarte, nachdem Android die App beendet hat. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession, controller: ControllerInfo, isForPlayback: Boolean,
        ): ListenableFuture<MediaItemsWithStartPosition> = scope.future {
            loadQueue() ?: throw UnsupportedOperationException("Keine gespeicherte Warteschlange")
        }
    }
}
