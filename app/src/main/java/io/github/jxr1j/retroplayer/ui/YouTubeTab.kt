package io.github.jxr1j.retroplayer.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.download.Download
import io.github.jxr1j.retroplayer.download.DownloadState
import io.github.jxr1j.retroplayer.download.Hit
import io.github.jxr1j.retroplayer.download.OpenAlbum
import io.github.jxr1j.retroplayer.download.SaveFolder
import io.github.jxr1j.retroplayer.download.SearchKind
import io.github.jxr1j.retroplayer.library.LibraryIndex.Companion.titles
import io.github.jxr1j.retroplayer.playback.QueueEntry

/** Musik bei YouTube suchen und in den eigenen Ordner laden. */
@Composable
fun ColumnScope.YouTubeTab(app: App, player: PlayerViewModel) {
    val search by app.youTubeSearch.state.collectAsStateWithLifecycle()
    val downloads by app.downloads.all.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val text = rememberTextFieldState(search.text)
    val focus = LocalFocusManager.current
    var waiting by remember { mutableStateOf(emptyList<Hit>()) }
    var asking by remember { mutableStateOf(emptyList<Hit>()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            app.saveFolder.choose(uri)
            app.downloads.start(waiting)
        }
        waiting = emptyList()
    }
    val pickFolder = {
        // Die Dateiauswahl öffnet sich gleich im bisherigen Ordner.
        val near = settings.downloadFolder ?: app.library.state.value.folders.firstOrNull()?.treeUri
        try {
            picker.launch(near?.let(Uri::parse)?.let { DocumentsContract.buildDocumentUriUsingTree(it, DocumentsContract.getTreeDocumentId(it)) })
        } catch (_: ActivityNotFoundException) {
            player.say("Auf diesem Gerät fehlt die Android-Dateiauswahl.")
        }
    }
    val start = { hits: List<Hit> -> if (app.saveFolder.isReady) app.downloads.start(hits) else asking = hits }
    val submit = {
        focus.clearFocus()
        app.youTubeSearch.search(text.text.toString())
    }

    // Speichern und Fortschritt sind für einzelne Lieder und Alben gleich.
    val row: @Composable (Hit) -> Unit = { hit ->
        HitRow(hit, downloads[hit.key]?.state, { start(listOf(hit)) }, { app.downloads.cancel(hit) }, { uri -> player.play(listOf(entryOf(hit, uri))) })
    }
    // Ausserhalb der Treffer, damit sie nach einem Blick in ein Album noch an derselben Stelle stehen.
    val list = rememberLazyListState()
    LaunchedEffect(search.text, search.kind) { list.scrollToItem(0) }
    val open = search.open
    if (open != null) AlbumTracks(open, downloads, app.youTubeSearch::close, start, app.downloads::cancel, player::play, row)
    else {
        val beside = Skin.look.kindsBesideSearch
        val field: @Composable (Modifier) -> Unit = { modifier ->
            InputField(text, "Auf YouTube suchen", modifier, KeyboardOptions(imeAction = ImeAction.Search), "Titel oder Interpret", onSubmit = submit) {
                RowButton(Symbol.SEARCH, "Suchen", submit, image = Skin.look.searchImage)
            }
        }
        val kinds: @Composable (Modifier) -> Unit = { modifier ->
            val size = if (beside) 10.sp else 11.sp
            KeyGroup(
                listOf(
                    GroupKey("LIEDER", { app.youTubeSearch.search(text.text.toString(), SearchKind.SONGS) }, 1f, search.kind == SearchKind.SONGS, size),
                    GroupKey("ALBEN", { app.youTubeSearch.search(text.text.toString(), SearchKind.ALBUMS) }, 1f, search.kind == SearchKind.ALBUMS, size, "Alben auf YouTube"),
                    GroupKey("VIDEOS", { app.youTubeSearch.search(text.text.toString(), SearchKind.VIDEOS) }, 1f, search.kind == SearchKind.VIDEOS, size, role = Role.LAST_KIND),
                ),
                modifier, Role.KIND,
            )
        }
        if (beside) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                field(Modifier.weight(1f))
                kinds(Modifier.width(156.dp).height(32.dp))
            }
        } else {
            field(Modifier.fillMaxWidth())
            kinds(Modifier.fillMaxWidth().height(32.dp))
        }

        // Was noch lädt, bleibt oben sichtbar, auch wenn man schon das Nächste sucht. Ohne Suche steht alles Geladene da.
        val found = remember(search.hits) { search.hits.mapTo(HashSet()) { it.url } }
        val (singles, inAlbums) = downloads.values.partition { it.hit.album == null }
        val rows = singles.filter { it.hit.url !in found && (it.state.active || search.text.isEmpty()) }.map { it.hit } + search.hits
        // Von einem ladenden Album steht nur eine Zeile da, nicht jeder Titel.
        val loading = inAlbums.groupBy { it.hit.album }.filterValues { all -> search.text.isEmpty() || all.any { it.state.active } }.keys.filterNotNull()
        val albums = (loading + search.albums).distinctBy { it.url }
        val empty = when {
            rows.isNotEmpty() || albums.isNotEmpty() -> null
            search.busy -> "Suche läuft …"
            else -> search.problem ?: "Suche Lieder oder ganze Alben und lade sie in deinen Ordner.\n\nNur dafür geht Yuamp ins Internet."
        }
        ListWell(Modifier.fillMaxWidth().weight(1f), list, empty) {
            items(albums, key = { it.url }) { album ->
                val (status, color) = statusOf(inAlbums.filter { it.hit.album == album }.map { it.state })
                ListRow(album.title.uppercase(), status ?: album.artist, Symbol.DISC, { app.youTubeSearch.open(album) }, color) {
                    RowButton(Symbol.OPEN, "${album.title} öffnen", { app.youTubeSearch.open(album) })
                }
            }
            items(rows, key = { it.key }) { row(it) }
            if (search.hasMore || search.busy) {
                item {
                    TextKey(
                        if (search.busy) "SUCHE LÄUFT …" else "WEITERE TREFFER", app.youTubeSearch::more,
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(36.dp), !search.busy,
                    )
                }
            }
            // Treffer bleiben stehen, auch wenn das Nachladen scheitert.
            search.problem?.let { problem -> item { Txt(problem, Modifier.padding(12.dp), Skin.signal, 12.sp, maxLines = 4, fixed = false) } }
        }
    }

    Row(Modifier.fillMaxWidth().height(34.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        val folder = settings.downloadFolder?.let(SaveFolder::nameOf)
        Txt(if (folder == null) "NOCH KEIN ORDNER GEWÄHLT" else "SPEICHERT IN: ${folder.uppercase()}", Modifier.weight(1f), if (Skin.look.light) Skin.text else Skin.textDim, 11.5.sp)
        TextKey(if (folder == null) "WÄHLEN" else "ÄNDERN", pickFolder, Modifier.width(74.dp).fillMaxHeight(), description = "Ordner für Downloads wählen", role = Role.ACCENT)
    }

    if (asking.isNotEmpty()) {
        val hits = asking
        ConfirmDialog(
            "Ordner für Downloads", "Wähle einmal den Ordner, in dem deine Downloads landen, am besten deinen Musikordner.", "Ordner wählen",
            onConfirm = { waiting = hits; pickFolder() }, onClose = { asking = emptyList() },
        )
    }
}

private fun entryOf(hit: Hit, uri: String) = QueueEntry(uri, hit.title, artist = hit.artist, album = hit.album?.title, durationMs = hit.durationMs)

/** Wie weit ein Album ist. Ohne begonnenen Titel gibt es nichts zu sagen. */
private fun statusOf(states: List<DownloadState>): Pair<String?, Color> {
    val done = states.count { it is DownloadState.Done }
    return when {
        states.isEmpty() -> null to Skin.textDim
        states.any { it.active } -> "Lädt • $done von ${states.size}" to Skin.accent
        done < states.size -> "${titles(states.size - done)} fehlgeschlagen" to Skin.signal
        else -> "${titles(done)} gespeichert" to Skin.accent
    }
}

/** Die Titelliste eines Albums mit einer Taste für alles auf einmal. */
@Composable
private fun ColumnScope.AlbumTracks(
    open: OpenAlbum, downloads: Map<String, Download>, onBack: () -> Unit, onStart: (List<Hit>) -> Unit, onCancel: (List<Hit>) -> Unit,
    onPlay: (List<QueueEntry>) -> Unit, row: @Composable (Hit) -> Unit,
) {
    SubHeader(open.album.title, onBack, null)
    val states = open.tracks.map { downloads[it.key]?.state }
    val saved = open.tracks.zip(states).mapNotNull { (hit, state) -> (state as? DownloadState.Done)?.let { entryOf(hit, it.uri) } }
    val missing = open.tracks.size - saved.size
    val key = Modifier.fillMaxWidth().height(38.dp)
    when {
        open.tracks.isEmpty() -> Unit
        states.any { it?.active == true } -> TextKey("${saved.size} VON ${open.tracks.size} GELADEN — ABBRECHEN", { onCancel(open.tracks) }, key, active = true, description = "Album abbrechen")
        missing == 0 -> TextKey("ALBUM ABSPIELEN", { onPlay(saved) }, key, active = true)
        else -> TextKey(if (saved.isEmpty()) "ALBUM LADEN — ${titles(missing).uppercase()}" else "REST LADEN — ${titles(missing).uppercase()}", { onStart(open.tracks) }, key, description = "Album laden")
    }
    ListWell(Modifier.fillMaxWidth().weight(1f), empty = if (open.busy) "Titel werden geholt …" else open.problem) {
        items(open.tracks, key = { it.key }) { row(it) }
    }
}

/** Ein Treffer: Titel, Kanal und Länge, rechts die Taste zum Herunterladen oder wie weit der Download ist. */
@Composable
private fun HitRow(hit: Hit, state: DownloadState?, onStart: () -> Unit, onCancel: () -> Unit, onPlay: (String) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 12.dp, end = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
        val number = if (hit.album == null) "" else "${hit.number.toString().padStart(2, '0')} • "
        // Im Album steht der Interpret nur da, wo er ein anderer ist.
        val line = listOf(hit.artist.takeIf { it != hit.album?.artist }.orEmpty(), hit.title).filter(String::isNotEmpty).joinToString(" — ")
        Txt((number + line).uppercase(), size = 13.sp, maxLines = 2, fixed = false)
        when (state) {
            is DownloadState.Failed -> Txt(state.reason, color = Skin.signal, size = 11.sp, maxLines = 4, fixed = false)
            is DownloadState.Done -> Txt("Gespeichert", color = Skin.accent, size = 11.sp, fixed = false)
            else -> Txt(
                listOfNotNull(hit.channel.takeIf { it.isNotEmpty() && hit.album == null }, hit.durationMs.takeIf { it > 0 }?.let(::formatTime)).joinToString(" • "),
                color = Skin.textDim, size = 11.sp, fixed = false,
            )
        }
    }
    val key = Modifier.width(86.dp).height(34.dp)
    when (state) {
        null -> TextKey("DOWNLOAD", onStart, key, description = "${hit.title} herunterladen")
        is DownloadState.Failed -> TextKey("NOCHMAL", onStart, key, description = "${hit.title} nochmals versuchen")
        is DownloadState.Done -> TextKey("ABSPIELEN", { onPlay(state.uri) }, key, active = true, description = "${hit.title} abspielen")
        DownloadState.Waiting -> ProgressKey("WARTET", 0, hit, onCancel, key)
        is DownloadState.Loading -> ProgressKey("${state.percent} %", state.percent, hit, onCancel, key)
    }
}

/** Zeigt den Fortschritt. Antippen bricht ab. */
@Composable
private fun ProgressKey(text: String, percent: Int, hit: Hit, onCancel: () -> Unit, modifier: Modifier) =
    Key(onCancel, modifier, "Download von ${hit.title} abbrechen, $text") {
        Box(
            Modifier.fillMaxWidth().fillMaxHeight().padding(3.dp).drawBehind {
                drawRect(Skin.look.listWell)
                drawRect(Skin.look.accentDeep.copy(alpha = 0.45f), size = Size(size.width * percent / 100f, size.height))
            },
            Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Txt(text, color = Skin.accent, size = 11.5.sp)
                SymbolIcon(Symbol.CLOSE, size = 9.dp, color = Skin.textDim)
            }
        }
    }
