package io.github.jxr1j.retroplayer.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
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
    /** Media3 entfernt die Adresse auf dem Weg zum Dienst, deshalb steht sie zusätzlich in den Anfragedaten. */
    fun toMediaItem(): MediaItem {
        val address = Uri.parse(uri)
        val extras = Bundle().apply {
            putString(KEY_MIME, mime)
            putLong(KEY_SIZE, size)
            putLong(KEY_DURATION, durationMs)
        }
        return MediaItem.Builder()
            .setMediaId(uri)
            .setUri(address)
            .setMimeType(mime)
            .setMediaMetadata(
                MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album)
                    .setIsPlayable(true).setIsBrowsable(false).build(),
            )
            .setRequestMetadata(
                MediaItem.RequestMetadata.Builder().setMediaUri(address).setExtras(extras).build(),
            )
            .build()
    }

    companion object {
        private const val KEY_MIME = "mime"
        private const val KEY_SIZE = "size"
        private const val KEY_DURATION = "duration"

        fun of(track: Track) = QueueEntry(
            track.uri, track.title,
            // Nur WMA braucht einen Hinweis. Alles andere erkennt Media3 zuverlässiger am Inhalt.
            mime = if (AudioFormats.isWma(track.name, track.mime)) AudioFormats.MIME_WMA else null,
            track.artist, track.album, track.size, track.tags?.durationMs ?: 0,
        )

        fun of(item: MediaItem): QueueEntry? {
            val address = item.requestMetadata.mediaUri ?: item.localConfiguration?.uri ?: return null
            val extras = item.requestMetadata.extras
            return QueueEntry(
                address.toString(), item.mediaMetadata.title?.toString().orEmpty(),
                extras?.getString(KEY_MIME) ?: item.localConfiguration?.mimeType,
                item.mediaMetadata.artist?.toString(), item.mediaMetadata.albumTitle?.toString(), extras?.getLong(KEY_SIZE) ?: 0,
                extras?.getLong(KEY_DURATION) ?: 0,
            )
        }
    }
}
