package io.github.jxr1j.retroplayer.download

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import io.github.jxr1j.retroplayer.library.Library
import io.github.jxr1j.retroplayer.playback.SettingsStore
import java.io.File
import java.io.IOException

/** Der Ordner, in dem Downloads landen. Er gehört zur Bibliothek, damit neue Titel dort gleich erscheinen. */
class SaveFolder(private val resolver: ContentResolver, private val library: Library, private val settings: SettingsStore) {
    private val current: Uri? get() = settings.state.value.downloadFolder?.let(Uri::parse)

    /** `false`, solange kein Ordner gewählt ist oder der Zugriff darauf fehlt. */
    val isReady: Boolean get() = current?.let(library::canSaveTo) == true

    fun choose(treeUri: Uri) {
        library.addForSaving(treeUri)
        settings.update { it.copy(downloadFolder = treeUri.toString()) }
    }

    /** Legt [file] unter [name] ab und gibt die Adresse zurück. Gibt es den Namen schon, hängt Android eine Nummer an. */
    @Throws(SaveException::class)
    fun save(file: File, name: String): String {
        val tree = current ?: throw SaveException("Wähle zuerst einen Ordner für die Downloads.")
        val document = try {
            // Android hängt sonst eine zweite Endung an, falls es «.m4a» anders einordnet.
            val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension) ?: "audio/mp4"
            DocumentsContract.createDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)), type, name)
        } catch (e: Exception) { // Je nach Anbieter kommt hier fast jede Art von Fehler.
            throw SaveException(NOT_WRITABLE, e)
        } ?: throw SaveException(NOT_WRITABLE)
        try {
            val out = resolver.openOutputStream(document, "w") ?: throw IOException("Nicht beschreibbar")
            out.use { target -> file.inputStream().use { it.copyTo(target) } }
        } catch (e: IOException) {
            try {
                DocumentsContract.deleteDocument(resolver, document)
            } catch (_: Exception) {
                // Der angefangene Rest lässt sich nicht löschen, die Meldung unten ist wichtiger.
            }
            throw SaveException("Die Datei liess sich nicht speichern. Ist genug Speicherplatz frei?", e)
        }
        return document.toString()
    }

    fun refreshLibrary() {
        current?.let(library::containing)?.let(library::rescan)
    }

    companion object {
        private const val NOT_WRITABLE = "In diesem Ordner lässt sich nichts speichern. Wähle unten einen anderen."

        /** Letzter Teil des Pfads, etwa «Musik» für `primary:Download/Musik`. */
        fun nameOf(treeUri: String): String = DocumentsContract.getTreeDocumentId(Uri.parse(treeUri)).substringAfterLast('/').substringAfterLast(':')
    }
}
