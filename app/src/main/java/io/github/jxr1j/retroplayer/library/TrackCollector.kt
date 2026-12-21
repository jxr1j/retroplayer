package io.github.jxr1j.retroplayer.library

/** Ein Eintrag in einem Ordner, unabhängig davon, woher er stammt. */
data class DocEntry(
    val id: String,
    val name: String,
    val isFolder: Boolean,
    val mime: String? = null,
    val size: Long = 0,
    val modified: Long = 0,
)

data class ScanResult(val tracks: List<Track>, val unsupported: Int)

/**
 * Geht einen Ordner samt Unterordnern durch. Zuerst kommen die Dateien eines Ordners, dann seine Unterordner,
 * beides in natürlicher Reihenfolge. In dieser Reihenfolge wird der Ordner auch abgespielt.
 *
 * Läuft ohne Rekursion, damit auch tief verschachtelte Ordner sicher sind, und besucht jeden Ordner nur einmal.
 */
suspend fun collectTracks(
    rootId: String,
    uriOf: (documentId: String) -> String,
    childrenOf: suspend (folderId: String) -> List<DocEntry>,
): ScanResult {
    val byName = compareBy<DocEntry, String>(NaturalOrder()) { it.name }
    val tracks = mutableListOf<Track>()
    var unsupported = 0
    val visited = hashSetOf(rootId)
    val pending = ArrayDeque(listOf(rootId to ""))
    while (pending.isNotEmpty()) {
        val (folderId, path) = pending.removeLast()
        val (folders, files) = childrenOf(folderId).partition { it.isFolder }
        for (file in files.sortedWith(byName)) {
            when (AudioFormats.kindOf(file.name, file.mime)) {
                AudioFormats.Kind.PLAYABLE ->
                    tracks += Track(uriOf(file.id), file.name, path, file.mime, file.size, file.modified)
                AudioFormats.Kind.UNSUPPORTED -> unsupported++
                AudioFormats.Kind.OTHER -> Unit
            }
        }
        // Umgekehrt ablegen, damit der erste Unterordner als nächster drankommt.
        for (folder in folders.sortedWith(byName.reversed())) {
            if (folder.name.startsWith(".") || !visited.add(folder.id)) continue
            pending.addLast(folder.id to if (path.isEmpty()) folder.name else "$path/${folder.name}")
        }
    }
    return ScanResult(tracks, unsupported)
}
