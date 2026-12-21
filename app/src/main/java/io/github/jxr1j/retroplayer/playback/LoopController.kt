package io.github.jxr1j.retroplayer.playback

import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage

/** Springt am Ende der A-B-Schleife zurück an ihren Anfang. */
class LoopController(private val player: ExoPlayer) : Player.Listener {
    private var settings = Settings()
    private var loop: Loop? = null
    private var alarm: PlayerMessage? = null

    init {
        player.addListener(this)
    }

    fun apply(settings: Settings) {
        this.settings = settings
        refresh()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refresh()

    /** Wer hinter das Ende springt, landet wieder in der Schleife. */
    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) returnIfPastEnd()
    }

    private fun refresh() {
        val wanted = settings.audibleLoop(player.currentMediaItem?.mediaId)
        if (wanted == loop) return
        loop = wanted
        alarm?.cancel()
        alarm = wanted?.endMs?.let { end ->
            // Der Player meldet sich genau an dieser Stelle. Das ist genauer, als die Zeit regelmässig abzufragen.
            player.createMessage { _, _ -> restart() }
                .setPosition(player.currentMediaItemIndex, end)
                .setLooper(Looper.getMainLooper())
                .setDeleteAfterDelivery(false)
                .send()
        }
        returnIfPastEnd()
    }

    private fun returnIfPastEnd() {
        val end = loop?.endMs ?: return
        if (player.currentPosition >= end) restart()
    }

    private fun restart() {
        loop?.let { player.seekTo(it.startMs) }
    }
}
