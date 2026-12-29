package io.github.jxr1j.retroplayer.library

import io.github.jxr1j.retroplayer.playback.AudioSource
import java.io.File
import java.io.IOException

/** Liest Titel, Interpret, Album und Länge aus einer Datei. */
object TagReader {
    /** Gibt immer ein Ergebnis zurück, notfalls ein leeres. Eine defekte Datei darf das Einlesen nicht aufhalten. */
    fun read(track: Track): Tags = try {
        AudioSource(track.uri).use { source ->
            val tags = source.tags
            Tags(
                tags["title"], tags["artist"], tags["album"], tags["album_artist"] ?: tags["albumartist"],
                leadingNumber(tags["disc"] ?: tags["discnumber"]), leadingNumber(tags["track"] ?: tags["tracknumber"]), source.info.durationMs,
            )
        }
    } catch (_: IOException) {
        Tags()
    }

    /** Eine Datei, die nicht aus der Bibliothek kommt, etwa über «Öffnen mit». */
    fun describe(file: File): Track? {
        if (!file.isFile) return null
        val track = Track(file.address, file.name, size = file.length(), modified = file.lastModified())
        return track.copy(tags = read(track))
    }
}
