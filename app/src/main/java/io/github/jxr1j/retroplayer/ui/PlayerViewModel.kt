package io.github.jxr1j.retroplayer.ui

import android.app.Application
import android.content.ComponentName
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.jxr1j.retroplayer.library.Track
import io.github.jxr1j.retroplayer.playback.PlaybackService
import io.github.jxr1j.retroplayer.playback.QueueEntry
import java.util.concurrent.ExecutionException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PlayerUi(
    val title: String? = null,
    val artist: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    /** `0`, solange die Länge nicht bekannt ist. */
    val durationMs: Long = 0,
    /** Stelle in der Warteschlange, ab 1. */
    val number: Int = 0,
    val count: Int = 0,
)

/** Fernbedienung für den [PlaybackService]. */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val mutableUi = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = mutableUi.asStateFlow()

    private var connection: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    init {
        viewModelScope.launch {
            while (true) {
                delay(250.milliseconds)
                if (mutableUi.subscriptionCount.value > 0 && controller?.isPlaying == true) refresh()
            }
        }
    }

    /** Bei jedem Anzeigen der App aufrufen. Verbindet neu, falls Android den Dienst inzwischen beendet hat. */
    fun connect() {
        if (connection != null) return
        val context = getApplication<Application>()
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).setListener(
            object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) = disconnect()
            },
        ).buildAsync()
        connection = future
        future.addListener(
            {
                if (connection !== future) return@addListener
                try {
                    controller = future.get().also {
                        it.addListener(
                            object : Player.Listener {
                                override fun onEvents(player: Player, events: Player.Events) = refresh()
                            },
                        )
                    }
                    refresh()
                } catch (_: ExecutionException) {
                    connection = null
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun play(tracks: List<Track>) = withController {
        if (tracks.isEmpty()) return@withController
        setMediaItems(tracks.map { QueueEntry.of(it).toMediaItem() }, 0, 0)
        prepare()
        play()
    }

    fun togglePlay() = withController {
        if (isPlaying) {
            pause()
        } else {
            // Nach einem Neustart oder Fehler ist der Player noch nicht bereit, am Ende der Liste geht es von vorn los.
            if (playbackState == Player.STATE_IDLE) prepare()
            if (playbackState == Player.STATE_ENDED) seekToDefaultPosition(0)
            play()
        }
    }

    fun next() = withController { seekToNext() }

    /** Springt an den Anfang des Titels, oder zum vorherigen, wenn er gerade erst begonnen hat. */
    fun previous() = withController { seekToPrevious() }

    fun seekTo(positionMs: Long) = withController { seekTo(positionMs) }

    private fun withController(action: MediaController.() -> Unit) {
        controller?.action()
    }

    private fun refresh() {
        val player = controller ?: return
        val hasItem = player.currentMediaItem != null
        mutableUi.value = PlayerUi(
            title = player.mediaMetadata.title?.toString().takeIf { hasItem },
            artist = player.mediaMetadata.artist?.toString().takeIf { hasItem },
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition.coerceAtLeast(0),
            durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0,
            number = if (hasItem) player.currentMediaItemIndex + 1 else 0,
            count = player.mediaItemCount,
        )
    }

    private fun disconnect() {
        connection?.let(MediaController::releaseFuture)
        connection = null
        controller = null
        mutableUi.value = mutableUi.value.copy(isPlaying = false)
    }

    override fun onCleared() = disconnect()
}
