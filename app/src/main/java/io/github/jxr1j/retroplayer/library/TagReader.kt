package io.github.jxr1j.retroplayer.library

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.inspector.MetadataRetriever
import io.github.jxr1j.retroplayer.playback.SourceFactory
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Liest Titel, Interpret, Album und Länge aus einer Datei. */
class TagReader(private val context: Context) {
    private val sources by lazy { SourceFactory(context) }

    /** Gibt immer ein Ergebnis zurück, notfalls ein leeres. Eine defekte Datei darf das Einlesen nicht aufhalten. */
    fun read(track: Track): Tags {
        val uri = Uri.parse(track.uri)
        val extension = track.name.substringAfterLast('.').lowercase()
        return when {
            AudioFormats.isWma(track.name, track.mime) -> fromAsf(uri)
            // Diese Formate liest Android nicht oder ohne Tags.
            extension in setOf("aif", "aiff", "aifc") -> fromMedia3(uri)
            else -> fromAndroid(uri) ?: fromMedia3(uri)
        } ?: Tags()
    }

    private fun fromAsf(uri: Uri): Tags? = try {
        context.contentResolver.openInputStream(uri)?.use { AsfTags.read(it.buffered()) }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun fromAndroid(uri: Uri): Tags? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            fun text(key: Int) = retriever.extractMetadata(key)?.trim()?.ifEmpty { null }
            Tags(
                title = text(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = text(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                album = text(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                albumArtist = text(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                disc = leadingNumber(text(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)),
                number = leadingNumber(text(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)),
                durationMs = text(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
            )
        } catch (_: RuntimeException) {
            null // So meldet Android defekte und unbekannte Dateien.
        } finally {
            try {
                retriever.release()
            } catch (_: IOException) {
                // Beim Aufräumen egal.
            }
        }
    }

    private fun fromMedia3(uri: Uri): Tags? = try {
        MetadataRetriever.Builder(context, MediaItem.fromUri(uri)).setMediaSourceFactory(sources).build().use { retriever ->
            val metadata = MediaMetadata.Builder()
            val groups = retriever.retrieveTrackGroups().get(10, TimeUnit.SECONDS)
            for (i in 0 until groups.length) groups[i].getFormat(0).metadata?.let(metadata::populateFromMetadata)
            val durationUs = retriever.retrieveDurationUs().get(10, TimeUnit.SECONDS)
            metadata.build().run {
                Tags(
                    title?.toString(), artist?.toString(), albumTitle?.toString(), albumArtist?.toString(),
                    discNumber ?: 0, trackNumber ?: 0, if (durationUs == C.TIME_UNSET) 0 else durationUs / 1000,
                )
            }
        }
    } catch (_: ExecutionException) {
        null
    } catch (_: TimeoutException) {
        null
    }
}
