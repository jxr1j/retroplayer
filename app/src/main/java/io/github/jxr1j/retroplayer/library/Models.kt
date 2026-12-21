package io.github.jxr1j.retroplayer.library

import kotlinx.serialization.Serializable

/** Angaben aus der Datei selbst. Alles kann fehlen. */
@Serializable
data class Tags(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val disc: Int = 0,
    val number: Int = 0,
    val durationMs: Long = 0,
)

/** Eine Audiodatei. [path] ist der Unterordner relativ zum gewählten Ordner, leer für den Ordner selbst. */
@Serializable
data class Track(
    val uri: String,
    val name: String,
    val path: String = "",
    val mime: String? = null,
    val size: Long = 0,
    val modified: Long = 0,
    /** `null`, solange die Tags noch nicht gelesen sind. */
    val tags: Tags? = null,
) {
    val title: String get() = tags?.title ?: AudioFormats.titleOf(name)
    val artist: String? get() = tags?.artist
    val album: String? get() = tags?.album

    /** Ob [other] dieselbe, unveränderte Datei ist, deren Tags man übernehmen kann. */
    fun isSameFile(other: Track) = uri == other.uri && size == other.size && modified == other.modified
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
