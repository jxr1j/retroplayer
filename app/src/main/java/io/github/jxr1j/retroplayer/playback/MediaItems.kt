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
data class QueueEntry(val uri: String, val title: String, val mime: String? = null) {
    /** Media3 entfernt die Adresse auf dem Weg zum Dienst, deshalb steht sie zusätzlich in den Anfragedaten. */
    fun toMediaItem(): MediaItem {
        val address = Uri.parse(uri)
        return MediaItem.Builder()
            .setMediaId(uri)
            .setUri(address)
            .setMimeType(mime)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setIsPlayable(true).setIsBrowsable(false).build())
            .setRequestMetadata(
                MediaItem.RequestMetadata.Builder().setMediaUri(address).setExtras(Bundle().apply { putString(KEY_MIME, mime) }).build(),
            )
            .build()
    }

    companion object {
        private const val KEY_MIME = "mime"

        fun of(track: Track) = QueueEntry(
            track.uri, track.title,
            // Nur WMA braucht einen Hinweis. Alles andere erkennt Media3 zuverlässiger am Inhalt.
            mime = if (AudioFormats.isWma(track.name, track.mime)) AudioFormats.MIME_WMA else null,
        )

        fun of(item: MediaItem): QueueEntry? {
            val address = item.requestMetadata.mediaUri ?: item.localConfiguration?.uri ?: return null
            return QueueEntry(
                address.toString(), item.mediaMetadata.title?.toString().orEmpty(),
                item.requestMetadata.extras?.getString(KEY_MIME) ?: item.localConfiguration?.mimeType,
            )
        }
    }
}
