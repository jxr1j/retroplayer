package io.github.jxr1j.retroplayer.download

import android.util.Log
import androidx.annotation.VisibleForTesting
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface DownloadState {
    data object Waiting : DownloadState
    data class Loading(val percent: Int) : DownloadState

    /** Gespeichert unter [uri]. */
    data class Done(val uri: String) : DownloadState
    data class Failed(val reason: String) : DownloadState

    val active get() = this is Waiting || this is Loading
}

data class Download(val hit: Hit, val state: DownloadState)

/** Lädt Titel einen nach dem anderen. [onStart] sorgt dafür, dass Android die App dabei nicht schlafen legt. */
class Downloads(
    private val scope: CoroutineScope,
    private val source: MusicSource,
    private val http: Http,
    private val cache: File,
    private val write: (source: File, target: File, hit: Hit) -> Unit,
    private val save: (File, name: String, folder: String?) -> String,
    /** Die Adresse einer schon gespeicherten Datei. */
    private val find: (name: String, folder: String?) -> String?,
    private val onStart: () -> Unit,
    private val onSaved: () -> Unit,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    @VisibleForTesting internal val mutableAll = MutableStateFlow(emptyMap<String, Download>())

    /** Alle Downloads seit dem Start der App, nach [Hit.key]. */
    val all: StateFlow<Map<String, Download>> = mutableAll.asStateFlow()
    private val jobs = HashMap<String, Job>()
    private val turn = Mutex()

    fun start(hit: Hit) = start(listOf(hit))

    /** Lädt, was davon noch fehlt, in dieser Reihenfolge. */
    fun start(hits: List<Hit>) {
        val missing = hits.filter { hit -> stateOf(hit).let { it == null || it is DownloadState.Failed } }
        if (missing.isEmpty()) return
        for (hit in missing) {
            set(hit, DownloadState.Waiting)
            jobs[hit.key] = scope.launch { turn.withLock { run(hit) } }
        }
        onStart()
    }

    fun cancel(hit: Hit) = cancel(listOf(hit))

    fun cancel(hits: List<Hit>) {
        val active = hits.filter { stateOf(it)?.active == true }.map { it.key }
        active.forEach { jobs.remove(it)?.cancel() }
        mutableAll.update { it - active.toSet() }
    }

    private fun stateOf(hit: Hit) = all.value[hit.key]?.state

    private suspend fun run(hit: Hit) {
        val result = try {
            // Ein unterbrochenes Album geht dort weiter, wo es stehen blieb. Einzelne Lieder können gleich heissen und doch andere sein.
            val present = if (hit.album == null) null else withContext(io) { find(fileName(hit), folderName(hit)) }
            DownloadState.Done(present ?: load(hit).also { onSaved() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { // Die Bibliothek wirft bei unerwarteten Antworten auch Laufzeitfehler.
            Log.w("Downloads", "Fehlgeschlagen: ${hit.url}", e)
            DownloadState.Failed(YouTube.explain(e)).also { if (YouTube.stopsAll(e)) stopWaiting(it) }
        }
        set(hit, result)
    }

    /** Sperrt YouTube oder fehlt das Netz, sollen die übrigen es nicht auch noch versuchen. */
    private fun stopWaiting(result: DownloadState) = all.value.values.filter { it.state is DownloadState.Waiting }.forEach {
        jobs.remove(it.hit.key)?.cancel()
        set(it.hit, result)
    }

    private suspend fun load(hit: Hit): String {
        set(hit, DownloadState.Loading(0))
        return withContext(io) {
            cache.mkdirs()
            val raw = File(cache, "roh")
            val song = File(cache, "fertig.m4a")
            try {
                val url = source.audioUrl(hit)
                http.download(url, raw) { part -> progress(hit, (part * 100).toInt()) }
                write(raw, song, hit)
                ensureActive()
                save(song, fileName(hit), folderName(hit))
            } finally {
                raw.delete()
                song.delete()
            }
        }
    }

    private fun set(hit: Hit, state: DownloadState) = mutableAll.update { it + (hit.key to Download(hit, state)) }

    /** Ein abgebrochener Download darf nicht wieder auftauchen, nur weil noch eine letzte Meldung unterwegs war. */
    private fun progress(hit: Hit, percent: Int) = mutableAll.update { all ->
        val old = all[hit.key]?.state
        if (old !is DownloadState.Loading || old.percent == percent) all else all + (hit.key to Download(hit, DownloadState.Loading(percent)))
    }

    companion object {
        /** «Interpret - Titel.m4a», in einem Album «01 Titel.m4a». */
        fun fileName(hit: Hit): String {
            val number = if (hit.album == null) "" else hit.number.toString().padStart(2, '0') + " "
            return number + cleaned(listOf(hit.artist.takeIf { it != hit.album?.artist }, hit.title), "Titel") + ".m4a"
        }

        /** Unterordner für ein Album: «Interpret - Album». */
        fun folderName(hit: Hit): String? = hit.album?.let { cleaned(listOf(it.artist, it.title), "Album") }

        /** Ohne Zeichen, die Android oder eine SD-Karte nicht erlaubt. */
        private fun cleaned(parts: List<String?>, fallback: String): String {
            val name = parts.filterNot { it.isNullOrBlank() }.joinToString(" - ")
                .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim(' ', '.')
            // Dateinamen dürfen höchstens 255 Bytes lang sein, Umlaute und Emojis brauchen mehrere.
            var end = name.length
            while (name.substring(0, end).encodeToByteArray().size > MAX_NAME_BYTES) end = name.offsetByCodePoints(end, -1)
            return name.substring(0, end).trim(' ', '.').ifEmpty { fallback }
        }

        private const val MAX_NAME_BYTES = 200
    }
}
