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
    val isReady: Boolean get() = settings.state.value.downloadFolder?.let(library::canSaveTo) == true

    fun choose(treeUri: Uri) {
        library.addForSaving(treeUri.toString())
        settings.update { it.copy(downloadFolder = treeUri.toString()) }
    }

    /**
     * Legt [file] unter [name] ab und gibt die Adresse zurück. Gibt es den Namen schon, hängt Android eine Nummer an.
     * [folder] ist ein Unterordner, der bei Bedarf entsteht.
     */
    @Throws(SaveException::class)
    fun save(file: File, name: String, folder: String? = null): String {
        val tree = current ?: throw SaveException("Wähle zuerst einen Ordner für die Downloads.")
        val document = try {
            // Android hängt sonst eine zweite Endung an, falls es «.m4a» anders einordnet.
            val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension) ?: "audio/mp4"
            val root = rootOf(tree)
            val parent = if (folder == null) root else childOf(root, folder) ?: DocumentsContract.createDocument(resolver, root, DocumentsContract.Document.MIME_TYPE_DIR, folder)
            parent?.let { DocumentsContract.createDocument(resolver, it, type, name) }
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

    /** Die Adresse der Datei [name] im Unterordner [folder], falls es sie schon gibt. */
    fun find(name: String, folder: String?): String? = try {
        current?.let(::rootOf)?.let { if (folder == null) it else childOf(it, folder) }?.let { childOf(it, name) }?.toString()
    } catch (_: Exception) { // Je nach Anbieter kommt hier fast jede Art von Fehler. Beim Speichern erscheint er dann richtig.
        null
    }

    private fun rootOf(tree: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    /** Android unterscheidet im gemeinsamen Speicher nicht zwischen Gross- und Kleinschreibung. */
    private fun childOf(parent: Uri, name: String): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(parent, DocumentsContract.getDocumentId(parent))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return resolver.query(children, columns, null, null, null)?.use { rows ->
            while (rows.moveToNext()) {
                if (rows.getString(1).equals(name, ignoreCase = true)) return@use DocumentsContract.buildDocumentUriUsingTree(parent, rows.getString(0))
            }
            null
        }
    }

    fun refreshLibrary() {
        settings.state.value.downloadFolder?.let(library::containing)?.let(library::rescan)
    }

    companion object {
        private const val NOT_WRITABLE = "In diesem Ordner lässt sich nichts speichern. Wähle unten einen anderen."

        /** Letzter Teil des Pfads, etwa «Musik» für `primary:Download/Musik`. */
        fun nameOf(treeUri: String): String = DocumentsContract.getTreeDocumentId(Uri.parse(treeUri)).substringAfterLast('/').substringAfterLast(':')
    }
}
