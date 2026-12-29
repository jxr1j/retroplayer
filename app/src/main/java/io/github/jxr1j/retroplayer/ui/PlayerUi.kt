package io.github.jxr1j.retroplayer.ui

import androidx.media3.common.Player
import io.github.jxr1j.retroplayer.playback.QueueEntry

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
