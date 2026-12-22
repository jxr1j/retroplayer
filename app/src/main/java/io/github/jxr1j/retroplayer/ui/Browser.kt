package io.github.jxr1j.retroplayer.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.library.LibraryIndex
import io.github.jxr1j.retroplayer.library.LibraryIndex.Companion.titles
import io.github.jxr1j.retroplayer.library.LibraryState
import io.github.jxr1j.retroplayer.library.MusicFolder
import io.github.jxr1j.retroplayer.library.Playlist
import io.github.jxr1j.retroplayer.library.Track
import io.github.jxr1j.retroplayer.library.TrackGroup
import io.github.jxr1j.retroplayer.playback.QueueEntry

/** Was die Listen auslösen können. Öffnet auch die nötigen Fenster. */
private class BrowserActions(val player: PlayerViewModel, val show: (BrowserDialog) -> Unit) {
    fun play(tracks: List<Track>, start: Int? = null) = player.play(tracks.map(QueueEntry::of), start)

    fun menu(title: String, entries: List<QueueEntry>, extra: List<MenuAction> = emptyList()) = show(
        BrowserDialog.Menu(
            title,
            listOf(
                MenuAction("Abspielen") { player.play(entries) },
                MenuAction("Als nächstes spielen") { player.playNext(entries) },
                MenuAction("An die Liste anhängen") { player.enqueue(entries) },
                MenuAction("Zu Playlist hinzufügen") { show(BrowserDialog.PickPlaylist(entries)) },
            ) + extra,
        ),
    )

    fun trackMenu(title: String, tracks: List<Track>, extra: List<MenuAction> = emptyList()) = menu(title, tracks.map(QueueEntry::of), extra)
}

private sealed interface BrowserDialog {
    class Menu(val title: String, val actions: List<MenuAction>) : BrowserDialog
    class PickPlaylist(val entries: List<QueueEntry>) : BrowserDialog
    class NewPlaylist(val entries: List<QueueEntry>) : BrowserDialog
    class RenamePlaylist(val id: String, val name: String) : BrowserDialog
    class Confirm(val title: String, val text: String, val button: String, val run: () -> Unit) : BrowserDialog
}

@Composable
fun Browser(app: App, player: PlayerViewModel, ui: PlayerUi, tab: Tab, modifier: Modifier = Modifier) {
    var dialog by remember { mutableStateOf<BrowserDialog?>(null) }
    val actions = remember(player) { BrowserActions(player) { dialog = it } }
    val library by app.library.state.collectAsStateWithLifecycle()
    val index by player.index.collectAsStateWithLifecycle()
    val playlists by app.playlists.all.collectAsStateWithLifecycle()
    val saved = rememberSaveableStateHolder()

    Column(modifier, Arrangement.spacedBy(6.dp)) {
        saved.SaveableStateProvider(tab) {
            when (tab) {
                Tab.QUEUE -> QueueTab(ui, actions)
                Tab.FOLDERS -> FolderTab(app, library, ui, actions)
                Tab.TITLES -> TitleTab(index, library, ui, actions)
                Tab.ALBUMS -> GroupTab(index.albums, library, "Album suchen", Pixels.DISC, ui, actions, "Keine Alben gefunden. Sie stammen aus den Angaben in den Dateien.") { it.title }
                Tab.ARTISTS -> GroupTab(index.artists, library, "Interpret suchen", Pixels.PERSON, ui, actions, "Keine Interpreten gefunden. Sie stammen aus den Angaben in den Dateien.") { listOfNotNull(it.album, it.title).joinToString(" - ") }
                Tab.PLAYLISTS -> PlaylistTab(app, playlists, ui, actions)
            }
        }
    }

    val close = { dialog = null }
    when (val shown = dialog) {
        null -> Unit
        is BrowserDialog.Menu -> ActionMenu(shown.title, shown.actions, close)
        is BrowserDialog.Confirm -> ConfirmDialog(shown.title, shown.text, shown.button, shown.run, close)
        is BrowserDialog.PickPlaylist -> PlaylistPicker(playlists, close) { picked ->
            if (picked == null) {
                dialog = BrowserDialog.NewPlaylist(shown.entries)
            } else {
                app.playlists.add(picked.id, shown.entries)
                player.say("Zu «${picked.name}» hinzugefügt")
            }
        }
        is BrowserDialog.NewPlaylist -> InputDialog("Neue Playlist", "", "Speichern", onClose = close) { name ->
            app.playlists.create(name, shown.entries)
            player.say("Playlist «${name.trim()}» gespeichert")
        }
        is BrowserDialog.RenamePlaylist -> InputDialog("Umbenennen", shown.name, "Speichern", onClose = close) { app.playlists.rename(shown.id, it) }
    }
}

@Composable
private fun ColumnScope.QueueTab(ui: PlayerUi, actions: BrowserActions) {
    ReorderableEntries(
        ui.queue, ui.index, actions.player::jumpTo, actions.player::removeFromQueue, actions.player::moveInQueue, Modifier.fillMaxWidth().weight(1f),
        "Die Warteschlange ist leer.\n\nTippe unter «Ordner» auf einen Ordner, um ihn abzuspielen.",
    )
    Row(Modifier.fillMaxWidth().height(38.dp), Arrangement.spacedBy(4.dp)) {
        TextButton("Als Playlist speichern", { actions.show(BrowserDialog.NewPlaylist(ui.queue)) }, Modifier.weight(1.9f).fillMaxHeight(), ui.queue.isNotEmpty(), size = 12.sp)
        TextButton(
            "Leeren",
            { actions.show(BrowserDialog.Confirm("Liste leeren", "Alle ${titles(ui.count)} aus der Warteschlange nehmen? Die Dateien bleiben.", "Leeren", actions.player::clearQueue)) },
            Modifier.weight(0.8f).fillMaxHeight(), ui.queue.isNotEmpty(), size = 12.sp,
        )
        QueueTime(ui, actions.player, Modifier.weight(1.3f).fillMaxHeight())
    }
}

/** Gespielte Zeit und Länge der ganzen Warteschlange, sofern alle Längen bekannt sind. */
@Composable
private fun QueueTime(ui: PlayerUi, player: PlayerViewModel, modifier: Modifier) {
    val position by player.position.collectAsStateWithLifecycle()
    val (before, total) = remember(ui.queue, ui.index) {
        if (ui.queue.any { it.durationMs <= 0 }) 0L to 0L else ui.queue.take(ui.index.coerceAtLeast(0)).sumOf { it.durationMs } to ui.queue.sumOf { it.durationMs }
    }
    Box(modifier.bevel(raised = false, face = Retro.lcd), Alignment.Center) {
        ScreenText(if (total > 0) "${formatTime(before + position)}/${formatTime(total)}" else "", color = Retro.lcdGlow, size = 18.sp, fixed = true)
    }
}

@Composable
private fun ColumnScope.FolderTab(app: App, library: LibraryState, ui: PlayerUi, actions: BrowserActions) {
    var openTree by rememberSaveable { mutableStateOf<String?>(null) }
    var openPath by rememberSaveable { mutableStateOf("") }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) app.library.add(uri) }
    val folder = library.folders.find { it.treeUri == openTree }

    if (folder != null) {
        val content = remember(folder, openPath) { LibraryIndex.browse(folder, openPath) }
        val everything = remember(folder, openPath) { folder.tracks.filter { openPath.isEmpty() || it.path == openPath || it.path.startsWith("$openPath/") } }
        SubHeader(
            openPath.substringAfterLast('/').ifEmpty { folder.name },
            onBack = { if (openPath.isEmpty()) openTree = null else openPath = openPath.substringBeforeLast('/', "") },
            onPlay = { actions.play(everything) }.takeIf { everything.isNotEmpty() },
        )
        key(openTree, openPath) {
            ListWell(Modifier.fillMaxWidth().weight(1f), empty = "Dieser Ordner ist leer.".takeIf { content.folders.isEmpty() && content.tracks.isEmpty() }) {
                itemsIndexed(content.folders, key = { _, sub -> "/" + sub.path }) { _, sub ->
                    FolderLine(sub.name, titles(sub.tracks.size), sub.tracks, actions, onOpen = { openPath = sub.path })
                }
                // Ein angetippter Titel spielt den Ordner ab dieser Stelle, samt den Unterordnern danach.
                trackRows(content.tracks, ui.uri, ::lineOf, { at -> actions.play(everything, everything.indexOf(content.tracks[at])) }) { actions.trackMenu(it.title, listOf(it)) }
            }
        }
        return
    }

    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        TextButton(
            "Ordner wählen",
            {
                try {
                    pickFolder.launch(null)
                } catch (_: ActivityNotFoundException) {
                    actions.player.say("Auf diesem Gerät fehlt die Android-Dateiauswahl.")
                }
            },
            Modifier.weight(1f).height(44.dp),
        )
        TextButton("Neu einlesen", app.library::rescanAll, Modifier.weight(1f).height(44.dp), library.folders.isNotEmpty() && library.scanning.isEmpty())
    }
    ListWell(Modifier.fillMaxWidth().weight(1f), empty = EMPTY_LIBRARY.takeIf { library.loaded && library.folders.isEmpty() }) {
        itemsIndexed(library.folders, key = { _, it -> it.treeUri }) { _, it ->
            val scanning = it.treeUri in library.scanning
            val unreachable = it.treeUri in library.unreachable && !scanning
            val remove = MenuAction("Ordner entfernen") {
                actions.show(
                    BrowserDialog.Confirm("Ordner entfernen", "«${it.name}» verschwindet aus der App. Die Dateien bleiben auf dem Handy.", "Entfernen") { app.library.remove(it) },
                )
            }
            FolderLine(it.name, statusOf(it, scanning, unreachable), it.tracks, actions, remove, unreachable) { openTree = it.treeUri; openPath = "" }
        }
    }
}

/** Antippen spielt den Ordner, der Pfeil rechts öffnet ihn. */
@Composable
private fun FolderLine(name: String, detail: String, tracks: List<Track>, actions: BrowserActions, remove: MenuAction? = null, warn: Boolean = false, onOpen: () -> Unit) =
    ListRow(name, detail, Pixels.FOLDER, { if (tracks.isEmpty()) actions.player.say("In «$name» ist keine abspielbare Musik.") else actions.play(tracks) }, detailColor = if (warn) Retro.warning else Retro.listDim) {
        RowButton(Symbol.MENU, "Aktionen für $name", {
            if (tracks.isEmpty() && remove != null) actions.show(BrowserDialog.Menu(name, listOf(remove)))
            else actions.trackMenu(name, tracks, listOfNotNull(remove))
        })
        RowButton(Symbol.OPEN, "$name öffnen", onOpen)
    }

@Composable
private fun ColumnScope.TitleTab(index: LibraryIndex, library: LibraryState, ui: PlayerUi, actions: BrowserActions) {
    val search = rememberTextFieldState()
    val text = search.text.toString()
    SearchField(search, "Titel, Interpret oder Album suchen")
    val tracks = remember(index, text) { if (text.isBlank()) index.tracks else index.search(text) }
    ListWell(Modifier.fillMaxWidth().weight(1f), empty = emptyText(library, text, "Keine Titel gefunden.").takeIf { tracks.isEmpty() }) {
        trackRows(tracks, ui.uri, ::lineOf, { actions.play(tracks, it) }) { actions.trackMenu(it.title, listOf(it)) }
    }
}

@Composable
private fun ColumnScope.GroupTab(
    groups: List<TrackGroup>, library: LibraryState, searchHint: String, icon: Pixels, ui: PlayerUi, actions: BrowserActions, none: String, line: (Track) -> String,
) {
    val search = rememberTextFieldState()
    val text = search.text.toString()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val group = groups.find { it.key == open }
    if (group != null) {
        SubHeader(group.name, { open = null }, { actions.play(group.tracks) })
        ListWell(Modifier.fillMaxWidth().weight(1f)) {
            trackRows(group.tracks, ui.uri, line, { actions.play(group.tracks, it) }) { actions.trackMenu(it.title, listOf(it)) }
        }
        return
    }
    SearchField(search, searchHint)
    val shown = remember(groups, text) { LibraryIndex.filter(groups, text) }
    ListWell(Modifier.fillMaxWidth().weight(1f), empty = emptyText(library, text, none).takeIf { shown.isEmpty() }) {
        groupRows(shown, icon, actions) { open = it.key }
    }
}

private fun LazyListScope.groupRows(groups: List<TrackGroup>, icon: Pixels, actions: BrowserActions, onOpen: (TrackGroup) -> Unit) =
    itemsIndexed(groups, key = { _, group -> group.key }) { _, group ->
        ListRow(group.name, group.detail.ifEmpty { titles(group.tracks.size) }, icon, { onOpen(group) }) {
            RowButton(Symbol.PLAY, "${group.name} abspielen", { actions.play(group.tracks) })
            RowButton(Symbol.MENU, "Aktionen für ${group.name}", { actions.trackMenu(group.name, group.tracks) })
        }
    }

@Composable
private fun ColumnScope.PlaylistTab(app: App, playlists: List<Playlist>, ui: PlayerUi, actions: BrowserActions) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val playlist = playlists.find { it.id == open }
    if (playlist != null) {
        SubHeader(playlist.name, { open = null }, { actions.player.play(playlist.entries) }.takeIf { playlist.entries.isNotEmpty() })
        ReorderableEntries(
            playlist.entries, playlist.entries.indexOfFirst { it.uri == ui.uri },
            { actions.player.play(playlist.entries, it) }, { app.playlists.removeAt(playlist.id, it) }, { from, to -> app.playlists.move(playlist.id, from, to) },
            Modifier.fillMaxWidth().weight(1f), "Diese Playlist ist leer.\n\nFüge Titel über das Menü mit den drei Punkten hinzu.",
        )
        return
    }
    TextButton("Neue Playlist", { actions.show(BrowserDialog.NewPlaylist(emptyList())) }, Modifier.fillMaxWidth().height(42.dp))
    ListWell(Modifier.fillMaxWidth().weight(1f), empty = "Noch keine Playlist gespeichert.".takeIf { playlists.isEmpty() }) {
        itemsIndexed(playlists, key = { _, it -> it.id }) { _, it ->
            ListRow(it.name, titles(it.entries.size), Pixels.NOTE, { open = it.id }) {
                RowButton(Symbol.PLAY, "${it.name} abspielen", { if (it.entries.isEmpty()) actions.player.say("«${it.name}» ist leer.") else actions.player.play(it.entries) })
                RowButton(Symbol.MENU, "Aktionen für ${it.name}", {
                    actions.menu(
                        it.name, it.entries,
                        listOf(
                            MenuAction("Umbenennen") { actions.show(BrowserDialog.RenamePlaylist(it.id, it.name)) },
                            MenuAction("Löschen") {
                                actions.show(BrowserDialog.Confirm("Playlist löschen", "«${it.name}» löschen? Die Dateien bleiben auf dem Handy.", "Löschen") { app.playlists.delete(it.id) })
                            },
                        ),
                    )
                })
            }
        }
    }
}

@Composable
private fun SearchField(state: TextFieldState, hint: String) {
    val focus = LocalFocusManager.current
    RetroTextField(state, hint, Modifier.fillMaxWidth(), KeyboardOptions(imeAction = ImeAction.Search), hint, onSubmit = focus::clearFocus) {
        if (state.text.isEmpty()) PixelIcon(Pixels.SEARCH, Modifier.padding(horizontal = 14.dp), 16.dp, Retro.labelDim)
        else RowButton(Symbol.CLOSE, "Suche löschen", { state.clearText(); focus.clearFocus() }, iconSize = 12.dp)
    }
}

private fun lineOf(track: Track) = lineOf(track.title, track.artist)

private fun emptyText(library: LibraryState, search: String, none: String) = when {
    library.folders.isEmpty() -> EMPTY_LIBRARY
    search.isNotBlank() -> "Nichts gefunden zu «${search.trim()}»."
    library.scanning.isNotEmpty() || library.tagsPending > 0 -> "Wird eingelesen …"
    else -> none
}

private const val EMPTY_LIBRARY = "Noch kein Ordner gewählt.\n\nTippe unter «Ordner» auf «Ordner wählen». Android erlaubt «Download» selbst nicht, einen Unterordner davon aber schon."

private fun statusOf(folder: MusicFolder, scanning: Boolean, unreachable: Boolean): String {
    if (scanning) return "Wird eingelesen …"
    if (unreachable) return "Nicht erreichbar, nochmals wählen"
    val count = if (folder.tracks.isEmpty()) "Keine Musik gefunden" else titles(folder.tracks.size)
    return if (folder.unsupported == 0) count else "$count · ${folder.unsupported} nicht abspielbar"
}
