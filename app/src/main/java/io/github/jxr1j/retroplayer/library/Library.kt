package io.github.jxr1j.retroplayer.library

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

/** Zugriff auf Ordner. Jedes System hat seinen eigenen; hier heisst ein Ordner einfach nach seiner Adresse, dem «key». */
interface FolderAccess {
    /** @throws IOException wenn der Ordner nicht mehr erreichbar ist. */
    suspend fun scan(key: String): ScanResult

    /** @throws IOException wenn der Ordner nicht mehr erreichbar ist. */
    fun nameOf(key: String): String

    /** Name, solange der Ordner noch nicht gelesen ist. */
    fun fallbackName(key: String): String

    /** Sichert den Zugriff dauerhaft. */
    fun keep(key: String)
    fun release(key: String)
    fun isReadable(key: String): Boolean
    fun isWritable(key: String): Boolean

    /** Ob [inner] in [outer] liegt oder derselbe Ordner ist. */
    fun contains(outer: String, inner: String): Boolean
}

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
    private val access: FolderAccess,
    storage: File,
    private val scope: CoroutineScope,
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
            val lost = saved.map { it.treeUri }.filterNot(access::isReadable)
            mutableState.update { current ->
                val known = current.folders.map { it.treeUri }
                current.copy(
                    folders = saved.filter { it.treeUri !in known } + current.folders,
                    unreachable = current.unreachable + lost,
                    loaded = true,
                )
            }
            readMissingTags()
        }
    }

    fun add(key: String) {
        access.keep(key)
        mutableState.update { current ->
            if (current.folders.any { it.treeUri == key }) current
            else current.copy(folders = current.folders + MusicFolder(key, access.fallbackName(key)))
        }
        rescan(listOf(key))
    }

    /** Der eingelesene Ordner, in dem [key] liegt. Das kann auch der Ordner selbst sein. */
    fun containing(key: String): MusicFolder? = state.value.folders.find { access.contains(it.treeUri, key) }

    /** Macht [key] zum Speicherort für Downloads, samt Schreibzugriff. Die Titel daraus erscheinen in der Bibliothek. */
    fun addForSaving(key: String) {
        // Ein Unterordner eines gewählten Ordners wird schon eingelesen, sonst stünde jeder Titel zweimal da.
        if (containing(key) == null) add(key) else access.keep(key)
    }

    fun canSaveTo(key: String): Boolean = access.isWritable(key) && containing(key) != null

    fun remove(folder: MusicFolder) {
        mutableState.update { current ->
            current.copy(
                folders = current.folders.filter { it.treeUri != folder.treeUri },
                unreachable = current.unreachable - folder.treeUri,
            )
        }
        access.release(folder.treeUri)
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
                val result = access.scan(key)
                MusicFolder(key, access.nameOf(key), result.tracks, result.unsupported)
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

    private companion object {
        const val TAG_READERS = 4

        /** So viele Titel erscheinen jeweils miteinander, damit die Ansichten nicht für jeden einzeln neu aufgebaut werden. */
        const val TAG_GROUP = 200
    }
}
