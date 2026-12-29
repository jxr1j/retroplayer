package io.github.jxr1j.retroplayer.library

import java.text.Normalizer
import java.util.Locale

/** Eine Gruppe von Titeln, etwa ein Album oder ein Interpret. */
data class TrackGroup(val key: String, val name: String, val detail: String, val tracks: List<Track>)

/** Ein Unterordner in der Ordneransicht. [tracks] enthält auch alles aus tieferen Ordnern, in Abspielreihenfolge. */
data class SubFolder(val name: String, val path: String, val tracks: List<Track>)

/** Eine über ihren Dateinamen gefundene Datei. [place] ist der Ordner, etwa «Musik / Alben / Nordwand». */
data class FileHit(val track: Track, val place: String)

data class FolderContent(val folders: List<SubFolder>, val tracks: List<Track>)

/** Zeigt die Titel nach Name, Album und Interpret und durchsucht sie. Wird bei jeder Änderung neu aufgebaut. */
class LibraryIndex(folders: List<MusicFolder>) {
    /** Überlappen sich gewählte Ordner, erscheint jede Datei trotzdem nur einmal. */
    private val all: List<Track> = folders.flatMap { it.tracks }
        .distinctBy { it.uri.substringBefore("/tree/") + "/" + it.uri.substringAfterLast("/document/") }

    val tracks: List<Track> = all.sortedWith(compareBy(NaturalOrder()) { it.title })
    val albums: List<TrackGroup> = groupAlbums()
    val artists: List<TrackGroup> = groupArtists()

    private val searchable: List<Pair<Track, String>> =
        tracks.map { it to fold(listOfNotNull(it.title, it.artist, it.album, it.tags?.albumArtist, it.name).joinToString("\n")) }

    /** Jedes Wort muss vorkommen, egal wo. Gross/klein und Akzente spielen keine Rolle: «beyonce» findet «Beyoncé». */
    fun search(text: String): List<Track> {
        val words = words(text)
        if (words.isEmpty()) return emptyList()
        return searchable.filter { (_, content) -> words.all { it in content } }.map { it.first }
    }

    private val files: List<Pair<FileHit, String>> by lazy {
        val shown = all.mapTo(HashSet()) { it.uri }
        folders.flatMap { folder ->
            folder.tracks.filter { it.uri in shown }.map { track ->
                FileHit(track, (listOf(folder.name) + track.path.split('/')).filter { it.isNotEmpty() }.joinToString(" / ")) to fold(track.name)
            }
        }.sortedWith(compareBy(NaturalOrder()) { it.first.track.name })
    }

    /** Dateien, deren Name samt Endung jedes gesuchte Wort enthält. Titel und Interpret zählen hier nicht. */
    fun searchFiles(text: String): List<FileHit> {
        val words = words(text)
        if (words.isEmpty()) return emptyList()
        return files.filter { (_, name) -> words.all { it in name } }.map { it.first }
    }

    private fun groupAlbums(): List<TrackGroup> = all.filter { it.album != null }
        .groupBy { track ->
            // «Greatest Hits» gibt es oft. Ohne Albuminterpret entscheidet deshalb der Ordner, was zusammengehört.
            val owner = track.tags?.albumArtist ?: (rootOf(track) + "/" + track.path.replace(DISC_FOLDER, ""))
            fold(track.album.orEmpty()) + "\n" + fold(owner)
        }
        .map { (key, tracks) ->
            val artists = tracks.mapNotNull { it.tags?.albumArtist ?: it.artist }.distinct()
            TrackGroup(key, tracks.first().album.orEmpty(), if (artists.size > 1) "Verschiedene" else artists.firstOrNull().orEmpty(), tracks.sortedWith(ALBUM_ORDER))
        }
        .sortedWith(compareBy<TrackGroup, String>(NaturalOrder()) { it.name }.thenBy(NaturalOrder()) { it.detail })

    private fun groupArtists(): List<TrackGroup> = all.filter { it.artist != null }
        .groupBy { fold(it.artist.orEmpty()) }
        .map { (key, tracks) ->
            val albums = tracks.mapNotNull { it.album }.distinct().size
            val detail = if (albums == 0) titles(tracks.size) else "${titles(tracks.size)} · ${if (albums == 1) "1 Album" else "$albums Alben"}"
            TrackGroup(key, tracks.first().artist.orEmpty(), detail, tracks.sortedWith(compareBy<Track, String>(NaturalOrder()) { it.album.orEmpty() }.then(ALBUM_ORDER)))
        }
        .sortedWith(compareBy(NaturalOrder()) { it.name })

    companion object {
        private val DISC_FOLDER = Regex("/?(cd|disc|disk)[ _-]*\\d+$", RegexOption.IGNORE_CASE)
        private val ACCENTS = Regex("\\p{Mn}+")

        private val ALBUM_ORDER = compareBy<Track> { it.tags?.disc ?: 0 }.thenBy { it.tags?.number ?: 0 }.thenBy(NaturalOrder()) { it.name }

        /** Der gewählte Ordner, zu dem ein Titel gehört. Auf dem Computer sind Adressen gewöhnliche Pfade. */
        private fun rootOf(track: Track): String =
            if ("/document/" in track.uri) track.uri.substringBefore("/document/")
            else track.uri.removeSuffix(track.name).trimEnd('/').removeSuffix(track.path)

        private fun fold(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase(Locale.ROOT)

        private fun words(text: String) = fold(text).split(' ').filter { it.isNotEmpty() }

        /** Ob jedes Wort von [text] irgendwo in [content] vorkommt. Ohne Wörter passt alles. */
        fun matches(text: String, vararg content: String?): Boolean {
            val words = words(text)
            return words.isEmpty() || fold(content.filterNotNull().joinToString("\n")).let { folded -> words.all { it in folded } }
        }

        /** Alben oder Interpreten, deren Name oder Beschreibung alle gesuchten Wörter enthält. */
        fun filter(groups: List<TrackGroup>, text: String): List<TrackGroup> {
            val words = words(text)
            return if (words.isEmpty()) groups else groups.filter { group -> fold(group.name + "\n" + group.detail).let { content -> words.all { it in content } } }
        }

        fun titles(count: Int) = if (count == 1) "1 Titel" else "$count Titel"

        /** Was direkt in [path] liegt. */
        fun browse(folder: MusicFolder, path: String): FolderContent {
            val prefix = if (path.isEmpty()) "" else "$path/"
            val inside = folder.tracks.filter { it.path.startsWith(prefix) && it.path != path }
            return FolderContent(
                folders = inside.groupBy { it.path.removePrefix(prefix).substringBefore('/') }
                    .map { (name, tracks) -> SubFolder(name, prefix + name, tracks) }
                    .sortedWith(compareBy(NaturalOrder()) { it.name }),
                tracks = folder.tracks.filter { it.path == path },
            )
        }
    }
}
