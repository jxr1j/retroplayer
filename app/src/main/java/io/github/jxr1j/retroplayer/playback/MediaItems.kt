package io.github.jxr1j.retroplayer.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

private const val KEY_MIME = "mime"
private const val KEY_SIZE = "size"
private const val KEY_DURATION = "duration"

/** Media3 entfernt die Adresse auf dem Weg zum Dienst, deshalb steht sie zusätzlich in den Anfragedaten. */
fun QueueEntry.toMediaItem(): MediaItem {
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

fun MediaItem.toQueueEntry(): QueueEntry? {
    val address = requestMetadata.mediaUri ?: localConfiguration?.uri ?: return null
    val extras = requestMetadata.extras
    return QueueEntry(
        address.toString(), mediaMetadata.title?.toString().orEmpty(),
        extras?.getString(KEY_MIME) ?: localConfiguration?.mimeType,
        mediaMetadata.artist?.toString(), mediaMetadata.albumTitle?.toString(), extras?.getLong(KEY_SIZE) ?: 0,
        extras?.getLong(KEY_DURATION) ?: 0,
    )
}
