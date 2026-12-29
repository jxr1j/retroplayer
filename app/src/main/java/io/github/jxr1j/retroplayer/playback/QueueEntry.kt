package io.github.jxr1j.retroplayer.playback

import io.github.jxr1j.retroplayer.library.AudioFormats
import io.github.jxr1j.retroplayer.library.Track
import kotlinx.serialization.Serializable

/** Ein Titel in der Warteschlange, so weit er zum Abspielen und Speichern nötig ist. */
@Serializable
data class QueueEntry(
    val uri: String,
    val title: String,
    val mime: String? = null,
    val artist: String? = null,
    val album: String? = null,
    /** Dateigrösse, um die Bitrate zu schätzen, wenn die Datei sie nicht nennt. */
    val size: Long = 0,
    /** Länge laut Tags, `0` wenn unbekannt. */
    val durationMs: Long = 0,
) {

    companion object {
        fun of(track: Track) = QueueEntry(
            track.uri, track.title,
            // Nur WMA braucht einen Hinweis. Alles andere erkennt Media3 zuverlässiger am Inhalt.
            mime = if (AudioFormats.isWma(track.name, track.mime)) AudioFormats.MIME_WMA else null,
            track.artist, track.album, track.size, track.tags?.durationMs ?: 0,
        )
    }
}
