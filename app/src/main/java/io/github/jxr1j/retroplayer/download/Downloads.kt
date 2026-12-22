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
    private val save: (File, name: String) -> String,
    private val onStart: () -> Unit,
    private val onSaved: () -> Unit,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    @VisibleForTesting internal val mutableAll = MutableStateFlow(emptyMap<String, Download>())

    /** Alle Downloads seit dem Start der App, nach Adresse. */
    val all: StateFlow<Map<String, Download>> = mutableAll.asStateFlow()
    private val jobs = HashMap<String, Job>()
    private val turn = Mutex()

    fun start(hit: Hit) {
        if (all.value[hit.url]?.state?.active == true) return
        set(hit, DownloadState.Waiting)
        jobs[hit.url] = scope.launch {
            val result = try {
                turn.withLock { DownloadState.Done(load(hit)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // Die Bibliothek wirft bei unerwarteten Antworten auch Laufzeitfehler.
                Log.w("Downloads", "Fehlgeschlagen: ${hit.url}", e)
                DownloadState.Failed(YouTube.explain(e))
            }
            set(hit, result)
            if (result is DownloadState.Done) onSaved()
        }
        onStart()
    }

    fun cancel(hit: Hit) {
        if (all.value[hit.url]?.state?.active != true) return
        jobs.remove(hit.url)?.cancel()
        mutableAll.update { it - hit.url }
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
                save(song, fileName(hit))
            } finally {
                raw.delete()
                song.delete()
            }
        }
    }

    private fun set(hit: Hit, state: DownloadState) = mutableAll.update { it + (hit.url to Download(hit, state)) }

    /** Ein abgebrochener Download darf nicht wieder auftauchen, nur weil noch eine letzte Meldung unterwegs war. */
    private fun progress(hit: Hit, percent: Int) = mutableAll.update { all ->
        val old = all[hit.url]?.state
        if (old !is DownloadState.Loading || old.percent == percent) all else all + (hit.url to Download(hit, DownloadState.Loading(percent)))
    }

    companion object {
        /** «Interpret - Titel.m4a», ohne Zeichen, die Android oder eine SD-Karte nicht erlaubt. */
        fun fileName(hit: Hit): String {
            val name = listOf(hit.artist, hit.title).filter { it.isNotBlank() }.joinToString(" - ")
                .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim(' ', '.')
            // Dateinamen dürfen höchstens 255 Bytes lang sein, Umlaute und Emojis brauchen mehrere.
            var end = name.length
            while (name.substring(0, end).encodeToByteArray().size > MAX_NAME_BYTES) end = name.offsetByCodePoints(end, -1)
            return name.substring(0, end).trim(' ', '.').ifEmpty { "Titel" } + ".m4a"
        }

        private const val MAX_NAME_BYTES = 200
    }
}
