package io.github.jxr1j.retroplayer.library

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.CoroutineScope
import java.io.File

/** Ordner über die Android-Dateiauswahl. Die gesicherten Rechte überstehen einen Neustart. */
class SafFolders(private val resolver: ContentResolver, private val scanner: FolderScanner = FolderScanner(resolver)) : FolderAccess {
    override suspend fun scan(key: String): ScanResult = scanner.scan(Uri.parse(key))

    override fun nameOf(key: String): String = scanner.nameOf(Uri.parse(key))

    override fun fallbackName(key: String): String =
        Uri.parse(key).lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.ifEmpty { null } ?: "Ordner"

    /** Ohne das wäre der Zugriff nach dem nächsten Neustart weg. */
    override fun keep(key: String) = try {
        resolver.takePersistableUriPermission(Uri.parse(key), READ_WRITE)
    } catch (_: SecurityException) {
        // Manche Anbieter erlauben nur das Lesen. Zum Abspielen genügt das.
        resolver.takePersistableUriPermission(Uri.parse(key), Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    override fun release(key: String) = try {
        resolver.releasePersistableUriPermission(Uri.parse(key), READ_WRITE)
    } catch (_: SecurityException) {
        // Der Zugriff war schon weg, etwa weil der Ordner gelöscht wurde.
    }

    override fun isReadable(key: String) = resolver.persistedUriPermissions.any { it.isReadPermission && it.uri.toString() == key }

    override fun isWritable(key: String) = resolver.persistedUriPermissions.any { it.isWritePermission && it.uri.toString() == key }

    override fun contains(outer: String, inner: String): Boolean {
        val outerUri = Uri.parse(outer)
        val innerUri = Uri.parse(inner)
        val outerId = DocumentsContract.getTreeDocumentId(outerUri)
        val innerId = DocumentsContract.getTreeDocumentId(innerUri)
        return outerUri.authority == innerUri.authority && (innerId == outerId || innerId.startsWith("$outerId/"))
    }

    private companion object {
        const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

/** Die Bibliothek mit Ordnern aus der Android-Dateiauswahl. */
fun Library(
    resolver: ContentResolver, storage: File, scope: CoroutineScope,
    scanner: FolderScanner = FolderScanner(resolver), readTags: (Track) -> Tags,
) = Library(SafFolders(resolver, scanner), storage, scope, readTags)

fun Library.add(treeUri: Uri) = add(treeUri.toString())
