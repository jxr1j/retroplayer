package io.github.jxr1j.retroplayer.library

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import io.github.jxr1j.retroplayer.JsonFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
)

/** Die gewählten Ordner und ihre Titel. Der Zugriff wird dauerhaft gesichert und übersteht einen Neustart. */
class Library(
    private val resolver: ContentResolver,
    storage: File,
    private val scope: CoroutineScope,
    private val scanner: FolderScanner = FolderScanner(resolver),
) {
    private val file = JsonFile(File(storage, "library.json"), ListSerializer(MusicFolder.serializer()))
    private val mutableState = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = mutableState.asStateFlow()

    /** Es wird immer nur ein Ordner aufs Mal eingelesen. */
    private val scanLock = Mutex()
    private val saveLock = Mutex()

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
        }
    }

    fun add(treeUri: Uri) {
        // Ohne diesen Aufruf wäre der Zugriff nach dem nächsten Neustart weg.
        resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val key = treeUri.toString()
        mutableState.update { current ->
            if (current.folders.any { it.treeUri == key }) current
            else current.copy(folders = current.folders + MusicFolder(key, fallbackName(treeUri)))
        }
        rescan(listOf(key))
    }

    fun remove(folder: MusicFolder) {
        mutableState.update { current ->
            current.copy(
                folders = current.folders.filter { it.treeUri != folder.treeUri },
                unreachable = current.unreachable - folder.treeUri,
            )
        }
        try {
            resolver.releasePersistableUriPermission(Uri.parse(folder.treeUri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // Der Zugriff war schon weg, etwa weil der Ordner gelöscht wurde.
        }
        save()
    }

    fun rescanAll() = rescan(state.value.folders.map { it.treeUri })

    private fun rescan(keys: List<String>) {
        mutableState.update { it.copy(scanning = it.scanning + keys) }
        scope.launch {
            for (key in keys) {
                scanLock.withLock { scanOne(key) }
                save()
            }
        }
    }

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
            current.copy(
                // Bei einem Fehler bleiben die bisherigen Titel stehen; der Ordner könnte auf einer SD-Karte liegen.
                folders = if (scanned == null) current.folders
                else current.folders.map { if (it.treeUri == key) scanned else it },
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
}
