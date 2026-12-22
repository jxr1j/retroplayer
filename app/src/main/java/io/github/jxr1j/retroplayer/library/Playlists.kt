package io.github.jxr1j.retroplayer.library

import io.github.jxr1j.retroplayer.JsonFile
import io.github.jxr1j.retroplayer.playback.QueueEntry
import java.io.File
import java.util.UUID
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

@Serializable
data class Playlist(val id: String, val name: String, val entries: List<QueueEntry> = emptyList())

/** Die gespeicherten Playlists. Jede Änderung landet sofort auf der Platte. */
class Playlists(storage: File, private val scope: CoroutineScope) {
    private val file = JsonFile(File(storage, "playlists.json"), ListSerializer(Playlist.serializer()))
    private val mutableAll = MutableStateFlow<List<Playlist>>(emptyList())
    val all: StateFlow<List<Playlist>> = mutableAll.asStateFlow()
    private val saveLock = Mutex()

    init {
        scope.launch {
            val saved = withContext(Dispatchers.IO) { file.read() }.orEmpty()
            mutableAll.update { current -> saved + current }
        }
    }

    fun create(name: String, entries: List<QueueEntry>) = change { it + Playlist(UUID.randomUUID().toString(), name.trim(), entries) }

    fun rename(id: String, name: String) = edit(id) { it.copy(name = name.trim()) }

    fun delete(id: String) = change { all -> all.filter { it.id != id } }

    fun add(id: String, entries: List<QueueEntry>) = edit(id) { it.copy(entries = it.entries + entries) }

    fun remove(id: String, rows: Set<Int>) = edit(id) { it.copy(entries = it.entries.filterIndexed { row, _ -> row !in rows }) }

    fun move(id: String, from: Int, to: Int) = edit(id) { it.copy(entries = it.entries.moved(from, to)) }

    private fun edit(id: String, action: (Playlist) -> Playlist) = change { all -> all.map { if (it.id == id) action(it) else it } }

    private fun change(action: (List<Playlist>) -> List<Playlist>) {
        mutableAll.update(action)
        scope.launch(Dispatchers.IO) { saveLock.withLock { file.write(mutableAll.value) } }
    }
}

/** Dieselbe Liste, mit dem Eintrag von [from] an der Stelle [to]. Ungültige Stellen ändern nichts. */
fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (from !in indices || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }
