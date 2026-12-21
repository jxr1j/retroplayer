package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player

/**
 * Springt bei einer nicht abspielbaren Datei zum nächsten Titel, statt stehen zu bleiben.
 *
 * Hört auf, sobald so viele Titel hintereinander gescheitert sind, wie die Warteschlange lang ist (höchstens [MAX_IN_A_ROW]).
 * Sonst würde ein Ordner voller defekter Dateien mit «Wiederholen» endlos weiterspringen.
 */
class SkipBrokenTracks(private val player: Player, private val onSkipped: (title: String) -> Unit) : Player.Listener {
    private var failedInARow = 0

    override fun onPlayerError(error: PlaybackException) {
        failedInARow++
        onSkipped(player.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty())
        if (failedInARow < minOf(player.mediaItemCount, MAX_IN_A_ROW) && player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.prepare()
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) failedInARow = 0
    }

    companion object {
        const val MAX_IN_A_ROW = 25
    }
}
