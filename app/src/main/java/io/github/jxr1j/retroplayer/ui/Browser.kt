package io.github.jxr1j.retroplayer.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
fun Browser(
    app: App, player: PlayerViewModel, ui: PlayerUi, tab: Tab, onTab: (Tab) -> Unit, onPickFolder: () -> Unit, modifier: Modifier = Modifier,
    /** Statt des Reiters [tab] die Suche nach Dateinamen zeigen. */
    findingFiles: Boolean = false,
) {
    var dialog by remember { mutableStateOf<BrowserDialog?>(null) }
    val actions = remember(player) { BrowserActions(player) { dialog = it } }
    val library by app.library.state.collectAsStateWithLifecycle()
    val index by player.index.collectAsStateWithLifecycle()
    val playlists by app.playlists.all.collectAsStateWithLifecycle()
    val saved = rememberSaveableStateHolder()

    Column(modifier, Arrangement.spacedBy(8.dp)) {
        if (findingFiles) FileSearch(index, library, ui, actions) else saved.SaveableStateProvider(tab) {
            when (tab) {
                Tab.QUEUE -> QueueTab(app, playlists, ui, actions, onTab, onPickFolder)
                Tab.FOLDERS -> FolderTab(app, library, ui, actions, onPickFolder)
                Tab.TITLES -> TitleTab(index, library, ui, actions)
                Tab.ALBUMS -> GroupTab(index.albums, library, "Album suchen", Symbol.DISC, ui, actions, "Keine Alben gefunden. Sie stammen aus den Angaben in den Dateien.") { it.title }
                Tab.ARTISTS -> GroupTab(index.artists, library, "Interpret suchen", Symbol.PERSON, ui, actions, "Keine Interpreten gefunden. Sie stammen aus den Angaben in den Dateien.") { listOfNotNull(it.album, it.title).joinToString(" — ") }
                Tab.PLAYLISTS -> PlaylistTab(app, playlists, ui, actions)
                Tab.YOUTUBE -> YouTubeTab(app, player)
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
private fun ColumnScope.QueueTab(app: App, playlists: List<Playlist>, ui: PlayerUi, actions: BrowserActions, onTab: (Tab) -> Unit, onPickFolder: () -> Unit) {
    val picking = remember { Picking() }
    val player = actions.player
    val search = rememberTextFieldState()
    var searching by rememberSaveable { mutableStateOf(false) }
    if (searching) SearchField(search, "Liste durchsuchen", focused = true) { searching = false }
    ReorderableEntries(
        ui.queue, ui.index, picking, player::jumpTo, player::moveInQueue, Modifier.fillMaxWidth().weight(1f),
        "Die Warteschlange ist leer.\n\nTippe unter «Ordner» auf einen Ordner, um ihn abzuspielen.", search.text.toString(),
    )
    ListFooter(ui.queue) {
        FooterKey("+ ADD", {
            actions.show(
                BrowserDialog.Menu(
                    "Hinzufügen",
                    listOf(
                        MenuAction("Titel aus der Bibliothek") { onTab(Tab.TITLES) },
                        MenuAction("Ordner wählen", run = onPickFolder),
                    ) + playlists.filter { it.entries.isNotEmpty() }.map { MenuAction("Playlist «${it.name}»") { player.enqueue(it.entries) } },
                ),
            )
        }, description = "Hinzufügen")
        val clear = {
            actions.show(BrowserDialog.Confirm("Liste leeren", "Alle ${titles(ui.count)} aus der Warteschlange nehmen? Die Dateien bleiben.", "Leeren", player::clearQueue))
        }
        RemoveKeys(ui.queue, picking, actions, player::removeFromQueue, "Alle entfernen", clear)
        FooterKey("MISC", {
            actions.show(
                BrowserDialog.Menu(
                    "Weiteres",
                    listOf(
                        MenuAction("Als Playlist speichern") { actions.show(BrowserDialog.NewPlaylist(ui.queue)) },
                        MenuAction("Liste durchsuchen") { searching = true },
                        MenuAction("Ordner neu einlesen") { app.library.rescanAll(); player.say("Die Ordner werden neu eingelesen.") },
                    ).drop(if (ui.queue.isEmpty()) 2 else 0),
                ),
            )
        }, description = "Weiteres")
    }
}

/** SEL wählt Titel aus, REM entfernt sie. Ohne Auswahl fragt REM, was weg soll. */
@Composable
private fun RemoveKeys(entries: List<QueueEntry>, picking: Picking, actions: BrowserActions, onRemove: (Set<Int>) -> Unit, allLabel: String, onRemoveAll: () -> Unit) {
    FooterKey("− REM", {
        if (picking.rows.isNotEmpty()) {
            onRemove(picking.rows)
            picking.finish()
        } else {
            actions.show(BrowserDialog.Menu("Entfernen", listOf(MenuAction("Titel auswählen") { if (!picking.active) picking.toggleActive() }, MenuAction(allLabel, run = onRemoveAll))))
        }
    }, entries.isNotEmpty(), description = "Entfernen")
    FooterKey("SEL", picking::toggleActive, entries.isNotEmpty(), picking.active, "Auswählen")
}

@Composable
private fun ColumnScope.FolderTab(app: App, library: LibraryState, ui: PlayerUi, actions: BrowserActions, onPickFolder: () -> Unit) {
    var openTree by rememberSaveable { mutableStateOf<String?>(null) }
    var openPath by rememberSaveable { mutableStateOf("") }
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

    Row(Modifier.fillMaxWidth().height(38.dp), Arrangement.spacedBy(7.dp)) {
        TextKey("ORDNER WÄHLEN", onPickFolder, Modifier.weight(1f).fillMaxHeight())
        TextKey("NEU EINLESEN", app.library::rescanAll, Modifier.weight(1f).fillMaxHeight(), library.folders.isNotEmpty() && library.scanning.isEmpty())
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
    ListRow(name.uppercase(), detail, Symbol.FOLDER, { if (tracks.isEmpty()) actions.player.say("In «$name» ist keine abspielbare Musik.") else actions.play(tracks) }, detailColor = if (warn) Skin.signal else Skin.textDim) {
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
    groups: List<TrackGroup>, library: LibraryState, searchHint: String, icon: Symbol, ui: PlayerUi, actions: BrowserActions, none: String, line: (Track) -> String,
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

private fun LazyListScope.groupRows(groups: List<TrackGroup>, icon: Symbol, actions: BrowserActions, onOpen: (TrackGroup) -> Unit) =
    itemsIndexed(groups, key = { _, group -> group.key }) { _, group ->
        ListRow(group.name.uppercase(), group.detail.ifEmpty { titles(group.tracks.size) }, icon, { onOpen(group) }) {
            RowButton(Symbol.PLAY, "${group.name} abspielen", { actions.play(group.tracks) })
            RowButton(Symbol.MENU, "Aktionen für ${group.name}", { actions.trackMenu(group.name, group.tracks) })
        }
    }

@Composable
private fun ColumnScope.PlaylistTab(app: App, playlists: List<Playlist>, ui: PlayerUi, actions: BrowserActions) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val playlist = playlists.find { it.id == open }
    val search = rememberTextFieldState()
    val text = search.text.toString()
    if (playlist != null) {
        SubHeader(playlist.name, { open = null; search.clearText() }, { actions.player.play(playlist.entries) }.takeIf { playlist.entries.isNotEmpty() })
        val picking = remember(open) { Picking() }
        if (playlist.entries.isNotEmpty()) SearchField(search, "In dieser Playlist suchen")
        ReorderableEntries(
            playlist.entries, playlist.entries.indexOfFirst { it.uri == ui.uri }, picking,
            { actions.player.play(playlist.entries, it) }, { from, to -> app.playlists.move(playlist.id, from, to) },
            Modifier.fillMaxWidth().weight(1f), "Diese Playlist ist leer.\n\nFüge Titel über das Menü mit den drei Punkten hinzu.",
            text,
        )
        val delete = {
            actions.show(BrowserDialog.Confirm("Playlist löschen", "«${playlist.name}» löschen? Die Dateien bleiben auf dem Handy.", "Löschen") { app.playlists.delete(playlist.id) })
        }
        ListFooter(playlist.entries) {
            RemoveKeys(playlist.entries, picking, actions, { rows -> app.playlists.remove(playlist.id, rows) }, "Ganze Playlist löschen", delete)
        }
        return
    }
    TextKey("NEUE PLAYLIST", { actions.show(BrowserDialog.NewPlaylist(emptyList())) }, Modifier.fillMaxWidth().height(38.dp))
    if (playlists.isNotEmpty()) SearchField(search, "Playlist oder Titel suchen")
    // Eine Playlist passt über ihren Namen oder über Titel, die darin stehen.
    val found = remember(playlists, text) {
        playlists.map { it to if (text.isBlank() || LibraryIndex.matches(text, it.name)) null else it.entries.count { entry -> entry.matches(text) } }.filter { (_, hits) -> hits != 0 }
    }
    val empty = if (playlists.isEmpty()) "Noch keine Playlist gespeichert." else "Nichts gefunden zu «${text.trim()}».".takeIf { found.isEmpty() }
    ListWell(Modifier.fillMaxWidth().weight(1f), empty = empty) {
        items(found, key = { (it, _) -> it.id }) { (it, hits) ->
            val openIt = {
                // Über den Namen gefunden, soll sie ganz erscheinen, über einen Titel gleich mit diesem.
                if (hits == null) search.clearText()
                open = it.id
            }
            ListRow(it.name.uppercase(), titles(it.entries.size) + if (hits == null) "" else " · $hits Treffer", Symbol.NOTE, openIt) {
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
private fun SearchField(state: TextFieldState, hint: String, focused: Boolean = false, onClose: (() -> Unit)? = null) {
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }
    if (focused) LaunchedEffect(Unit) { field.requestFocus() }
    InputField(state, hint, Modifier.fillMaxWidth().focusRequester(field), KeyboardOptions(imeAction = ImeAction.Search), hint, onSubmit = focus::clearFocus) {
        if (state.text.isEmpty() && onClose == null) SymbolIcon(Symbol.SEARCH, Modifier.padding(horizontal = 12.dp), 15.dp, Skin.textDim)
        else RowButton(Symbol.CLOSE, "Suche löschen", { state.clearText(); focus.clearFocus(); onClose?.invoke() }, iconSize = 12.dp)
    }
}

/** Sucht in allen Ordnern nach Dateinamen. Antippen spielt die Treffer ab dieser Datei. */
@Composable
private fun ColumnScope.FileSearch(index: LibraryIndex, library: LibraryState, ui: PlayerUi, actions: BrowserActions) {
    val search = rememberTextFieldState()
    val text = search.text.toString()
    SearchField(search, "Dateiname", focused = true)
    val hits = remember(index, text) { index.searchFiles(text) }
    val empty = when {
        hits.isNotEmpty() -> null
        library.folders.isEmpty() -> EMPTY_LIBRARY
        text.isBlank() -> "Durchsucht die Dateinamen in allen Ordnern."
        else -> "Keine Datei gefunden zu «${text.trim()}»."
    }
    ListWell(Modifier.fillMaxWidth().weight(1f), empty = empty) {
        itemsIndexed(hits, key = { _, hit -> hit.track.uri }) { at, (track, place) ->
            val length = track.tags?.durationMs?.takeIf { it > 0 }?.let { " • ${formatTime(it)}" }.orEmpty()
            // Der Dateiname steht da, wie er ist, nicht in Grossbuchstaben.
            ListRow(track.name, place + length, Symbol.NOTE, { actions.play(hits.map { it.track }, at) }, titleColor = if (track.uri == ui.uri) Skin.accent else Skin.text) {
                RowButton(Symbol.MENU, "Aktionen für ${track.name}", { actions.trackMenu(track.name, listOf(track)) })
            }
        }
    }
}

/** Öffnet die Ordnerauswahl von Android. */
@Composable
fun rememberFolderPicker(app: App, player: PlayerViewModel): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) app.library.add(uri) }
    return {
        try {
            launcher.launch(null)
        } catch (_: ActivityNotFoundException) {
            player.say("Auf diesem Gerät fehlt die Android-Dateiauswahl.")
        }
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
