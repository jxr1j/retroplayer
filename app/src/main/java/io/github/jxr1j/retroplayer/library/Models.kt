package io.github.jxr1j.retroplayer.library

import kotlinx.serialization.Serializable

/** Eine Audiodatei. [path] ist der Unterordner relativ zum gewählten Ordner, leer für den Ordner selbst. */
@Serializable
data class Track(
    val uri: String,
    val name: String,
    val path: String = "",
    val mime: String? = null,
    val size: Long = 0,
    val modified: Long = 0,
) {
    val title: String get() = AudioFormats.titleOf(name)
}

/** Ein über die Android-Dateiauswahl gewählter Ordner mit den zuletzt eingelesenen Titeln. */
@Serializable
data class MusicFolder(
    val treeUri: String,
    val name: String,
    val tracks: List<Track> = emptyList(),
    /** Audiodateien in Formaten, die der Player nicht beherrscht (z. B. APE). */
    val unsupported: Int = 0,
)
