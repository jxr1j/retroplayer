package io.github.jxr1j.retroplayer.library

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** Adresse einer Datei oder eines Ordners: der volle Pfad, immer mit «/». */
val File.address: String get() = absoluteFile.normalize().invariantSeparatorsPath

/** Gewöhnliche Ordner auf der Festplatte. Rechte braucht es dafür keine. */
object DiskFolders : FolderAccess {
    override suspend fun scan(key: String): ScanResult {
        val root = File(key)
        if (!root.isDirectory) throw IOException("Nicht gefunden: $key")
        return collectTracks(rootId = root.address, uriOf = { it }) { folder ->
            currentCoroutineContext().ensureActive()
            // Ein gesperrter Unterordner soll das Einlesen der übrigen nicht aufhalten.
            val files = File(folder).listFiles() ?: if (folder == root.address) throw IOException("Nicht lesbar: $key") else emptyArray()
            // Verknüpfte Ordner könnten im Kreis führen.
            files.filterNot { it.isDirectory && Files.isSymbolicLink(it.toPath()) }.map {
                DocEntry(it.address, it.name, it.isDirectory, size = it.length(), modified = it.lastModified())
            }
        }
    }

    override fun nameOf(key: String) = fallbackName(key)

    /** Bei einem ganzen Laufwerk ist der Name leer, dann eben «D:». */
    override fun fallbackName(key: String): String = File(key).name.ifEmpty { key.trimEnd('/').ifEmpty { key } }

    override fun keep(key: String) = Unit
    override fun release(key: String) = Unit
    override fun isReadable(key: String) = File(key).isDirectory

    /** Ob das Speichern wirklich geht, zeigt sich erst dort. Windows gibt hier keine verlässliche Antwort. */
    override fun isWritable(key: String) = File(key).isDirectory

    override fun contains(outer: String, inner: String) = File(inner).toPath().normalize().startsWith(File(outer).toPath().normalize())
}
