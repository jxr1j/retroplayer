package io.github.jxr1j.retroplayer.download

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SearchState(
    val text: String = "",
    val kind: SearchKind = SearchKind.SONGS,
    val hits: List<Hit> = emptyList(),
    val busy: Boolean = false,
    val hasMore: Boolean = false,
    /** Warum die letzte Suche nichts brachte. */
    val problem: String? = null,
)

/** Die Suche bei YouTube. Sie läuft nur, wenn man sie auslöst, nie schon beim Tippen. */
class YouTubeSearch(private val scope: CoroutineScope, private val source: MusicSource, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val mutableState = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = mutableState.asStateFlow()
    private var job: Job? = null
    private var next: (() -> HitPage)? = null

    fun search(text: String, kind: SearchKind = state.value.kind) {
        val wanted = text.trim()
        job?.cancel()
        next = null
        mutableState.value = SearchState(wanted, kind, busy = wanted.isNotEmpty())
        if (wanted.isNotEmpty()) load { source.search(wanted, kind) }
    }

    /** Hängt die nächsten Treffer an. */
    fun more() {
        val load = next ?: return
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, problem = null) }
        load(load)
    }

    private fun load(get: () -> HitPage) {
        job = scope.launch {
            try {
                val page = withContext(io) { get() }
                next = page.more
                mutableState.update { state ->
                    val hits = (state.hits + page.hits).distinctBy { it.url }
                    state.copy(
                        hits = hits, busy = false, hasMore = page.more != null,
                        problem = if (hits.isEmpty()) "Nichts gefunden zu «${state.text}»." else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // Die Bibliothek wirft bei unerwarteten Antworten auch Laufzeitfehler.
                Log.w("YouTubeSearch", "Suche fehlgeschlagen", e)
                mutableState.update { it.copy(busy = false, problem = YouTube.explain(e)) }
            }
        }
    }
}
