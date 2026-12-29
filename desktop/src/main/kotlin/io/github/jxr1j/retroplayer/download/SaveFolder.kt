package io.github.jxr1j.retroplayer.download

import io.github.jxr1j.retroplayer.library.DiskFolders
import io.github.jxr1j.retroplayer.library.Library
import io.github.jxr1j.retroplayer.library.address
import io.github.jxr1j.retroplayer.playback.SettingsStore
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** Der Ordner, in dem Downloads landen. Er gehört zur Bibliothek, damit neue Titel dort gleich erscheinen. */
class SaveFolder(private val library: Library, private val settings: SettingsStore) {
    private val current: String? get() = settings.state.value.downloadFolder

    /** `false`, solange kein Ordner gewählt ist oder er fehlt. */
    val isReady: Boolean get() = current?.let(library::canSaveTo) == true

    fun choose(folder: File) {
        library.addForSaving(folder.address)
        settings.update { it.copy(downloadFolder = folder.address) }
    }

    /**
     * Legt [file] unter [name] ab und gibt die Adresse zurück. Gibt es den Namen schon, kommt eine Nummer dazu.
     * [folder] ist ein Unterordner, der bei Bedarf entsteht.
     */
    @Throws(SaveException::class)
    fun save(file: File, name: String, folder: String? = null): String {
        val root = File(current ?: throw SaveException("Wähle zuerst einen Ordner für die Downloads."))
        val parent = if (folder == null) root else File(root, folder)
        if (!parent.isDirectory && !parent.mkdirs()) throw SaveException(NOT_WRITABLE)
        val target = try {
            free(parent, name)
        } catch (e: IOException) {
            throw SaveException(NOT_WRITABLE, e)
        }
        try {
            file.inputStream().use { source -> target.outputStream().use(source::copyTo) }
        } catch (e: IOException) {
            target.delete()
            throw SaveException("Die Datei liess sich nicht speichern. Ist genug Speicherplatz frei?", e)
        }
        return target.address
    }

    /** Legt die leere Datei gleich an, damit sie niemand anderes belegt. */
    private fun free(parent: File, name: String): File {
        val start = name.substringBeforeLast('.')
        val end = "." + name.substringAfterLast('.')
        for (number in 0..999) {
            val candidate = File(parent, if (number == 0) name else "$start ($number)$end")
            if (!candidate.exists()) return Files.createFile(candidate.toPath()).toFile()
        }
        throw IOException("Kein freier Name")
    }

    /** Die Adresse der Datei [name] im Unterordner [folder], falls es sie schon gibt. */
    fun find(name: String, folder: String?): String? {
        val root = File(current ?: return null)
        return File(if (folder == null) root else File(root, folder), name).takeIf(File::isFile)?.address
    }

    fun refreshLibrary() {
        current?.let(library::containing)?.let(library::rescan)
    }

    companion object {
        private const val NOT_WRITABLE = "In diesem Ordner lässt sich nichts speichern. Wähle unten einen anderen."

        fun nameOf(folder: String): String = DiskFolders.fallbackName(folder)
    }
}
