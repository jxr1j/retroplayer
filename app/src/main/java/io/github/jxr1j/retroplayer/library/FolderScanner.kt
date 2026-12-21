package io.github.jxr1j.retroplayer.library

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Liest Ordner über das Storage Access Framework. Direkt per Abfrage, weil DocumentFile pro Datei einzeln fragt. */
class FolderScanner(private val resolver: ContentResolver) {

    /** @throws IOException wenn der Ordner nicht mehr erreichbar ist. */
    suspend fun scan(treeUri: Uri): ScanResult = collectTracks(
        rootId = DocumentsContract.getTreeDocumentId(treeUri),
        uriOf = { DocumentsContract.buildDocumentUriUsingTree(treeUri, it).toString() },
        childrenOf = { folderId ->
            currentCoroutineContext().ensureActive()
            children(treeUri, folderId)
        },
    )

    /** @throws IOException wenn der Ordner nicht mehr erreichbar ist. */
    fun nameOf(treeUri: Uri): String {
        val document = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        return query(document, arrayOf(Document.COLUMN_DISPLAY_NAME)) { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: throw IOException("Ordner ohne Namen: $treeUri")
    }

    private fun children(treeUri: Uri, folderId: String): List<DocEntry> {
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED,
        )
        return query(DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderId), columns) { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2)
                    add(
                        DocEntry(
                            id, name, isFolder = mime == Document.MIME_TYPE_DIR, mime,
                            size = cursor.getLong(3), modified = cursor.getLong(4),
                        ),
                    )
                }
            }
        }
    }

    private fun <T> query(uri: Uri, columns: Array<String>, read: (android.database.Cursor) -> T): T {
        // Je nach Dateianbieter kommt bei gelöschten Ordnern oder entzogenem Zugriff ein anderer Fehler.
        val cursor = try {
            resolver.query(uri, columns, null, null, null)
        } catch (e: SecurityException) {
            throw IOException("Kein Zugriff: $uri", e)
        } catch (e: IllegalArgumentException) {
            throw IOException("Nicht gefunden: $uri", e)
        } catch (e: IllegalStateException) {
            throw IOException("Nicht lesbar: $uri", e)
        } catch (e: UnsupportedOperationException) {
            throw IOException("Nicht unterstützt: $uri", e)
        }
        return cursor?.use(read) ?: throw IOException("Keine Antwort: $uri")
    }
}
