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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.download.DownloadState
import io.github.jxr1j.retroplayer.download.Hit
import io.github.jxr1j.retroplayer.download.SaveFolder
import io.github.jxr1j.retroplayer.download.SearchKind
import io.github.jxr1j.retroplayer.playback.QueueEntry

/** Musik bei YouTube suchen und in den eigenen Ordner laden. */
@Composable
fun ColumnScope.YouTubeTab(app: App, player: PlayerViewModel) {
    val search by app.youTubeSearch.state.collectAsStateWithLifecycle()
    val downloads by app.downloads.all.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val text = rememberTextFieldState(search.text)
    val focus = LocalFocusManager.current
    var waiting by remember { mutableStateOf<Hit?>(null) }
    var asking by remember { mutableStateOf<Hit?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            app.saveFolder.choose(uri)
            waiting?.let(app.downloads::start)
        }
        waiting = null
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
    val start = { hit: Hit -> if (app.saveFolder.isReady) app.downloads.start(hit) else asking = hit }
    val submit = {
        focus.clearFocus()
        app.youTubeSearch.search(text.text.toString())
    }

    InputField(text, "Auf YouTube suchen", Modifier.fillMaxWidth(), KeyboardOptions(imeAction = ImeAction.Search), "Titel oder Interpret", onSubmit = submit) {
        RowButton(Symbol.SEARCH, "Suchen", submit)
    }
    KeyGroup(
        listOf(
            GroupKey("LIEDER", { app.youTubeSearch.search(text.text.toString(), SearchKind.SONGS) }, 1f, search.kind == SearchKind.SONGS, 11.sp),
            GroupKey("VIDEOS", { app.youTubeSearch.search(text.text.toString(), SearchKind.VIDEOS) }, 1f, search.kind == SearchKind.VIDEOS, 11.sp),
        ),
        Modifier.fillMaxWidth().height(32.dp),
    )

    // Was noch lädt, bleibt oben sichtbar, auch wenn man schon das Nächste sucht. Ohne Suche steht alles Geladene da.
    val found = remember(search.hits) { search.hits.mapTo(HashSet()) { it.url } }
    val rows = downloads.values.filter { it.hit.url !in found && (it.state.active || search.text.isEmpty()) }.map { it.hit } + search.hits
    val empty = when {
        rows.isNotEmpty() -> null
        search.busy -> "Suche läuft …"
        else -> search.problem ?: "Suche einen Titel und lade ihn in deinen Ordner.\n\nNur dafür geht Yuamp ins Internet."
    }
    val list = rememberLazyListState()
    LaunchedEffect(search.text, search.kind) { list.scrollToItem(0) }
    ListWell(Modifier.fillMaxWidth().weight(1f), list, empty) {
        itemsIndexed(rows, key = { _, hit -> hit.url }) { _, hit ->
            HitRow(
                hit, downloads[hit.url]?.state, { start(hit) }, { app.downloads.cancel(hit) },
                { uri -> player.play(listOf(QueueEntry(uri, hit.title, artist = hit.artist, durationMs = hit.durationMs))) },
            )
        }
        if (search.hasMore || search.busy) {
            item {
                TextKey(
                    if (search.busy) "SUCHE LÄUFT …" else "WEITERE TREFFER", app.youTubeSearch::more,
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(36.dp), !search.busy,
                )
            }
        }
        // Treffer bleiben stehen, auch wenn das Nachladen scheitert.
        search.problem?.let { problem -> item { Txt(problem, Modifier.padding(12.dp), Skin.orange, 12.sp, maxLines = 4, fixed = false) } }
    }

    Row(Modifier.fillMaxWidth().height(34.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        val folder = settings.downloadFolder?.let(SaveFolder::nameOf)
        Txt(if (folder == null) "NOCH KEIN ORDNER GEWÄHLT" else "SPEICHERT IN: ${folder.uppercase()}", Modifier.weight(1f), Skin.textDim, 11.5.sp)
        TextKey(if (folder == null) "WÄHLEN" else "ÄNDERN", pickFolder, Modifier.width(74.dp).fillMaxHeight(), description = "Ordner für Downloads wählen")
    }

    asking?.let { hit ->
        ConfirmDialog(
            "Ordner für Downloads", "Wähle einmal den Ordner, in dem deine Downloads landen, am besten deinen Musikordner.", "Ordner wählen",
            onConfirm = { waiting = hit; pickFolder() }, onClose = { asking = null },
        )
    }
}

/** Ein Treffer: Titel, Kanal und Länge, rechts die Taste zum Herunterladen oder wie weit der Download ist. */
@Composable
private fun HitRow(hit: Hit, state: DownloadState?, onStart: () -> Unit, onCancel: () -> Unit, onPlay: (String) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 12.dp, end = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
        Txt(listOf(hit.artist, hit.title).filter(String::isNotEmpty).joinToString(" — ").uppercase(), size = 13.sp, maxLines = 2, fixed = false)
        when (state) {
            is DownloadState.Failed -> Txt(state.reason, color = Skin.orange, size = 11.sp, maxLines = 4, fixed = false)
            is DownloadState.Done -> Txt("Gespeichert", color = Skin.lime, size = 11.sp, fixed = false)
            else -> Txt(
                listOfNotNull(hit.channel.takeIf(String::isNotEmpty), hit.durationMs.takeIf { it > 0 }?.let(::formatTime)).joinToString(" • "),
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
                drawRect(Skin.well)
                drawRect(Skin.limeDeep.copy(alpha = 0.45f), size = Size(size.width * percent / 100f, size.height))
            },
            Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Txt(text, color = Skin.lime, size = 11.5.sp)
                SymbolIcon(Symbol.CLOSE, size = 9.dp, color = Skin.textDim)
            }
        }
    }
