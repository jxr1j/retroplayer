package io.github.jxr1j.retroplayer.library

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import io.github.jxr1j.retroplayer.JsonFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer

data class LibraryState(
    val folders: List<MusicFolder> = emptyList(),
    /** Ordner, die gerade eingelesen werden. */
    val scanning: Set<String> = emptySet(),
    /** Ordner, die nicht mehr erreichbar sind, etwa weil sie gelöscht wurden. */
    val unreachable: Set<String> = emptySet(),
    val loaded: Boolean = false,
    /** Titel, deren Tags noch gelesen werden. */
    val tagsPending: Int = 0,
)

/** Die gewählten Ordner und ihre Titel. Der Zugriff wird dauerhaft gesichert und übersteht einen Neustart. */
class Library(
    private val resolver: ContentResolver,
    storage: File,
    private val scope: CoroutineScope,
    private val scanner: FolderScanner = FolderScanner(resolver),
    private val readTags: (Track) -> Tags,
) {
    private val file = JsonFile(File(storage, "library.json"), ListSerializer(MusicFolder.serializer()))
    private val mutableState = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = mutableState.asStateFlow()

    /** Es wird immer nur ein Ordner aufs Mal eingelesen. */
    private val scanLock = Mutex()
    private val saveLock = Mutex()
    private val tagLock = Mutex()

    init {
        scope.launch {
            val saved = withContext(Dispatchers.IO) { file.read() }.orEmpty()
            val granted = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }
            mutableState.update { current ->
                val known = current.folders.map { it.treeUri }
                current.copy(
                    folders = saved.filter { it.treeUri !in known } + current.folders,
                    unreachable = current.unreachable + saved.map { it.treeUri }.filter { it !in granted },
                    loaded = true,
                )
            }
            readMissingTags()
        }
    }

    fun add(treeUri: Uri) {
        keepAccess(treeUri)
        val key = treeUri.toString()
        mutableState.update { current ->
            if (current.folders.any { it.treeUri == key }) current
            else current.copy(folders = current.folders + MusicFolder(key, fallbackName(treeUri)))
        }
        rescan(listOf(key))
    }

    /** Der eingelesene Ordner, in dem [treeUri] liegt. Das kann auch der Ordner selbst sein. */
    fun containing(treeUri: Uri): MusicFolder? = state.value.folders.find { folder ->
        val known = Uri.parse(folder.treeUri)
        val inner = DocumentsContract.getTreeDocumentId(treeUri)
        val outer = DocumentsContract.getTreeDocumentId(known)
        known.authority == treeUri.authority && (inner == outer || inner.startsWith("$outer/"))
    }

    /** Macht [treeUri] zum Speicherort für Downloads, samt Schreibzugriff. Die Titel daraus erscheinen in der Bibliothek. */
    fun addForSaving(treeUri: Uri) {
        // Ein Unterordner eines gewählten Ordners wird schon eingelesen, sonst stünde jeder Titel zweimal da.
        if (containing(treeUri) == null) add(treeUri) else keepAccess(treeUri)
    }

    fun canSaveTo(treeUri: Uri): Boolean =
        resolver.persistedUriPermissions.any { it.uri == treeUri && it.isWritePermission } && containing(treeUri) != null

    /** Sichert den Zugriff dauerhaft. Ohne das wäre er nach dem nächsten Neustart weg. */
    private fun keepAccess(treeUri: Uri) = try {
        resolver.takePersistableUriPermission(treeUri, READ_WRITE)
    } catch (_: SecurityException) {
        // Manche Anbieter erlauben nur das Lesen. Zum Abspielen genügt das.
        resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun remove(folder: MusicFolder) {
        mutableState.update { current ->
            current.copy(
                folders = current.folders.filter { it.treeUri != folder.treeUri },
                unreachable = current.unreachable - folder.treeUri,
            )
        }
        try {
            resolver.releasePersistableUriPermission(Uri.parse(folder.treeUri), READ_WRITE)
        } catch (_: SecurityException) {
            // Der Zugriff war schon weg, etwa weil der Ordner gelöscht wurde.
        }
        save()
    }

    fun rescanAll() = rescan(state.value.folders.map { it.treeUri })

    fun rescan(folder: MusicFolder) = rescan(listOf(folder.treeUri))

    private fun rescan(keys: List<String>) {
        mutableState.update { it.copy(scanning = it.scanning + keys) }
        scope.launch {
            for (key in keys) {
                scanLock.withLock { scanOne(key) }
                save()
            }
            readMissingTags()
        }
    }

    /** Liest fehlende Tags im Hintergrund. Die Titel sind schon vorher abspielbar. */
    private suspend fun readMissingTags() = tagLock.withLock {
        val missing = state.value.folders.flatMap { it.tracks }.filter { it.tags == null }
        for (group in missing.chunked(TAG_GROUP)) {
            mutableState.update { current -> current.copy(tagsPending = current.folders.sumOf { f -> f.tracks.count { it.tags == null } }) }
            val read = withContext(Dispatchers.IO.limitedParallelism(TAG_READERS)) {
                group.map { track -> async { track.uri to readTags(track) } }.awaitAll().toMap()
            }
            mutableState.update { current -> current.copy(folders = current.folders.map { it.withTags(read) }) }
        }
        mutableState.update { it.copy(tagsPending = 0) }
        if (missing.isNotEmpty()) save()
    }

    private fun MusicFolder.withTags(read: Map<String, Tags>): MusicFolder =
        if (tracks.none { it.uri in read }) this
        else copy(tracks = tracks.map { track -> read[track.uri]?.let { track.copy(tags = it) } ?: track })

    private suspend fun scanOne(key: String) {
        val scanned = try {
            withContext(Dispatchers.IO) {
                val uri = Uri.parse(key)
                val result = scanner.scan(uri)
                MusicFolder(key, scanner.nameOf(uri), result.tracks, result.unsupported)
            }
        } catch (_: IOException) {
            null
        }
        mutableState.update { current ->
            // Tags unveränderter Dateien übernehmen, damit «Neu einlesen» schnell geht.
            val known = current.folders.find { it.treeUri == key }?.tracks.orEmpty().associateBy { it.uri }
            val fresh = scanned?.copy(
                tracks = scanned.tracks.map { track -> track.copy(tags = known[track.uri]?.takeIf(track::isSameFile)?.tags) },
            )
            current.copy(
                // Bei einem Fehler bleiben die bisherigen Titel stehen; der Ordner könnte auf einer SD-Karte liegen.
                folders = if (fresh == null) current.folders
                else current.folders.map { if (it.treeUri == key) fresh else it },
                scanning = current.scanning - key,
                unreachable = if (scanned == null) current.unreachable + key else current.unreachable - key,
            )
        }
    }

    private fun save() {
        scope.launch(Dispatchers.IO) { saveLock.withLock { file.write(state.value.folders) } }
    }

    private fun fallbackName(treeUri: Uri): String =
        treeUri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.ifEmpty { null } ?: "Ordner"

    private companion object {
        const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        const val TAG_READERS = 4

        /** So viele Titel erscheinen jeweils miteinander, damit die Ansichten nicht für jeden einzeln neu aufgebaut werden. */
        const val TAG_GROUP = 200
    }
}
