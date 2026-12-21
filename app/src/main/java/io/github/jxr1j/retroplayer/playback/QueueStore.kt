package io.github.jxr1j.retroplayer.playback

import io.github.jxr1j.retroplayer.JsonFile
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/**
 * Merkt sich Warteschlange und Stelle, damit es nach einem Neustart dort weitergeht.
 * Die Stelle liegt in einer eigenen kleinen Datei, weil sie viel öfter gespeichert wird als die Liste.
 */
class QueueStore(directory: File) {
    private val entriesFile = JsonFile(File(directory, "queue.json"), ListSerializer(QueueEntry.serializer()))
    private val placeFile = JsonFile(File(directory, "queue-place.json"), Place.serializer())

    @Serializable
    data class Place(val index: Int = 0, val positionMs: Long = 0, /** Schützt vor einer Stelle aus einer anderen Liste. */ val uri: String = "")

    data class Saved(val entries: List<QueueEntry>, val index: Int, val positionMs: Long)

    fun saveEntries(entries: List<QueueEntry>) = entriesFile.write(entries)

    fun savePlace(place: Place) = placeFile.write(place)

    fun load(): Saved? {
        val entries = entriesFile.read()?.ifEmpty { null } ?: return null
        val place = placeFile.read() ?: Place()
        return if (entries.getOrNull(place.index)?.uri == place.uri) Saved(entries, place.index, place.positionMs.coerceAtLeast(0))
        else Saved(entries, 0, 0)
    }
}
