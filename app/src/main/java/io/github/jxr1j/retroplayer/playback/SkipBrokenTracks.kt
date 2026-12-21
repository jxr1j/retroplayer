package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks

/**
 * Springt bei einer nicht abspielbaren Datei zum nächsten Titel, statt stehen zu bleiben.
 *
 * Hört auf, sobald so viele Titel hintereinander gescheitert sind, wie die Warteschlange lang ist (höchstens [MAX_IN_A_ROW]).
 * Sonst würde ein Ordner voller defekter Dateien mit «Wiederholen» endlos weiterspringen.
 */
class SkipBrokenTracks(private val player: Player, private val onSkipped: (title: String) -> Unit) : Player.Listener {
    private var failedInARow = 0

    override fun onPlayerError(error: PlaybackException) = skip()

    /**
     * Manche Dateien lassen sich öffnen, nur den Ton darin kann niemand entschlüsseln, etwa WMA Pro.
     * Der Player hält das nicht für einen Fehler und würde sie stumm bis zum Ende spielen.
     */
    override fun onTracksChanged(tracks: Tracks) {
        if (!tracks.isEmpty && !tracks.isTypeSelected(C.TRACK_TYPE_AUDIO)) skip()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying && player.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO)) failedInARow = 0
    }

    private fun skip() {
        failedInARow++
        onSkipped(player.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty())
        if (failedInARow < minOf(player.mediaItemCount, MAX_IN_A_ROW) && player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.prepare()
        } else {
            player.stop()
        }
    }

    companion object {
        const val MAX_IN_A_ROW = 25
    }
}
