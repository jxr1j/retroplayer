package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jxr1j.retroplayer.library.LibraryIndex
import io.github.jxr1j.retroplayer.library.Track
import io.github.jxr1j.retroplayer.library.moved
import io.github.jxr1j.retroplayer.playback.QueueEntry
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Eine Zeile für einen Ordner, ein Album, eine Playlist oder eine Datei. Rechts ist Platz für Knöpfe. */
@Composable
fun ListRow(title: String, detail: String, icon: Symbol, onClick: () -> Unit, detailColor: Color = Skin.textDim, titleColor: Color = Skin.text, buttons: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 50.dp).padding(start = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    SymbolIcon(icon, Modifier.padding(end = 12.dp), 16.dp, Skin.textDim)
    Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
        Txt(title, color = titleColor, size = 13.5.sp, fixed = false)
        if (detail.isNotEmpty()) Txt(detail, color = detailColor, size = 11.sp, fixed = false)
    }
    buttons()
}

/** Ein Titel: «01 • Interpret — Titel», rechts die Spielzeit. Der laufende leuchtet grün, [picked] ist zum Entfernen gewählt. */
@Composable
fun TrackRow(
    number: Int, line: String, durationMs: Long, current: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, picked: Boolean = false, lifted: Boolean = false,
    buttons: @Composable () -> Unit = {},
) = Row(
    modifier.fillMaxWidth()
        .drawBehind {
            if (current || picked || lifted) drawRect(if (picked || lifted) Skin.look.picked else Skin.look.wellLit)
            if (current) drawRect(Skin.accent, size = Size(3.5.dp.toPx(), size.height))
        }
        .clickable(onClick = onClick).semantics { selected = current || picked }.heightIn(min = TRACK_ROW).padding(start = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val dim = if (current) Skin.accent else Skin.textDim
    Txt(number.toString().padStart(2, '0'), color = dim, size = 13.sp, fixed = false)
    Txt("•", Modifier.padding(horizontal = 6.dp), dim, 13.sp, fixed = false)
    Txt(line.uppercase(), Modifier.weight(1f), if (current) Skin.accent else Skin.text, 13.sp, fixed = false)
    if (durationMs > 0) Txt("[${formatTime(durationMs)}]", Modifier.padding(start = 8.dp), dim, 13.sp, fixed = false)
    buttons()
}

val TRACK_ROW = 38.dp

/** Flacher Knopf am Ende einer Zeile. */
@Composable
fun RowButton(icon: Symbol, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, iconSize: Dp = 15.dp, image: Int? = null) = Box(
    modifier.width(38.dp).height(TRACK_ROW).clickable(onClickLabel = description, onClick = onClick).semantics { contentDescription = description },
    Alignment.Center,
) {
    if (image != null) Image(painterResource(image), contentDescription = null, Modifier.size(iconSize * 1.3f)) else SymbolIcon(icon, size = iconSize, color = Skin.textDim)
}

/** Dunkles Feld mit einer Liste und einem Rollbalken. */
@Composable
fun ListWell(modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(), empty: String? = null, content: LazyListScope.() -> Unit) =
    if (empty != null) {
        Hint(empty, modifier)
    } else {
        Panel(null, modifier, Skin.look.listWell, Skin.look.listRim) {
            LazyColumn(Modifier.fillMaxSize().padding(end = 8.dp), state, PaddingValues(vertical = 6.dp), content = content)
            Scrollbar(state, Modifier.align(Alignment.CenterEnd))
        }
    }

/** Was in einer leeren Liste steht. Die Figuren werden kleiner, wenn wenig Platz ist, und machen mit Tastatur ganz Platz. */
@Composable
private fun Hint(text: String, modifier: Modifier) = BoxWithConstraints(modifier) {
    val look = Skin.look
    val place = if (maxHeight < 90.dp && look.hintTile == null) null else Place.HINT
    val original = look.isOriginal
    Panel(place, Modifier.fillMaxSize(), look.listWell, look.listRim, scale = if (look.hintTile != null) 1f else (maxHeight / 215.dp).coerceIn(0.55f, 1f), tile = look.hintTile) {
        Box(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = if (original) 24.dp else 16.dp), if (original) Alignment.Center else BiasAlignment(0f, -0.5f)) {
            Txt(text, color = if (original) Skin.textDim else Skin.text, maxLines = 10, align = TextAlign.Center, fixed = false)
        }
    }
}

/** Schmaler Rollbalken zum Ziehen. Bei langen Listen kommt man damit schnell ans Ende. */
@Composable
private fun Scrollbar(state: LazyListState, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val range by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val visible = info.visibleItemsInfo.size
            if (visible == 0 || !(state.canScrollForward || state.canScrollBackward)) null
            else Triple(state.firstVisibleItemIndex, visible, info.totalItemsCount)
        }
    }
    val (first, visible, total) = range ?: return
    val current by rememberUpdatedState(first)
    val last by rememberUpdatedState((total - visible).coerceAtLeast(1))
    Box(
        modifier.width(16.dp).fillMaxHeight()
            .pointerInput(state) {
                var place = 0f
                detectVerticalDragGestures(onDragStart = { place = current.toFloat() }) { event, amount ->
                    event.consume()
                    place = (place + amount / (size.height - SCROLL_THUMB.toPx()) * last).coerceIn(0f, last.toFloat())
                    scope.launch { state.scrollToItem(Math.round(place)) }
                }
            }
            .drawBehind {
                val thumb = SCROLL_THUMB.toPx()
                val at = if (state.canScrollForward) first.toFloat() / last else 1f
                val width = 4.dp.toPx()
                val margin = 4.dp.toPx()
                drawRoundRect(
                    Skin.look.scrollbar, Offset(size.width - width - margin / 2, margin + at.coerceIn(0f, 1f) * (size.height - thumb - 2 * margin)), Size(width, thumb), CornerRadius(width / 2),
                )
            },
    )
}

private val SCROLL_THUMB = 34.dp

/** Titel aus der Bibliothek. Antippen spielt die ganze Ansicht ab diesem Titel. */
fun LazyListScope.trackRows(tracks: List<Track>, playingUri: String?, line: (Track) -> String, onPlay: (Int) -> Unit, onMenu: (Track) -> Unit) =
    itemsIndexed(tracks, key = { _, track -> track.uri }) { index, track ->
        TrackRow(index + 1, line(track), track.tags?.durationMs ?: 0, track.uri == playingUri, { onPlay(index) }) {
            RowButton(Symbol.MENU, "Aktionen für ${track.title}", { onMenu(track) })
        }
    }

/** Welche Zeilen einer Liste zum Entfernen gewählt sind. */
class Picking {
    /** `true`, solange Antippen auswählt statt abspielt. */
    var active by mutableStateOf(false)
        private set
    var rows by mutableStateOf(emptySet<Int>())
        private set

    fun toggleActive() {
        active = !active
        rows = emptySet()
    }

    fun toggle(row: Int) {
        rows = if (row in rows) rows - row else rows + row
    }

    fun finish() {
        active = false
        rows = emptySet()
    }
}

/** Eine Liste zum Umsortieren: Lange drücken und ziehen verschiebt einen Titel. Mit [search] stehen nur passende da, und die Reihenfolge ist fest. */
@Composable
fun ReorderableEntries(
    entries: List<QueueEntry>, currentIndex: Int, picking: Picking, onPlay: (Int) -> Unit, onMove: (Int, Int) -> Unit, modifier: Modifier = Modifier, empty: String,
    search: String = "",
) {
    // Während des Ziehens gilt die eigene Reihenfolge, beim Loslassen übernimmt sie der Player.
    // Der Griff behält seine Funktionen vom ersten Zeichnen. Sie dürfen deshalb nur auf Zustände zugreifen, die immer dieselben bleiben.
    val original by rememberUpdatedState(remember(entries) { numbered(entries) })
    var shown by remember { mutableStateOf(original) }
    var source by remember { mutableStateOf(entries) }
    if (source !== entries) {
        source = entries
        shown = original
    }
    val move by rememberUpdatedState(onMove)
    val list = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        shown = shown.moved(from.index, to.index)
        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }
    val playing = numberedKey(entries, currentIndex)
    LaunchedEffect(Unit) { if (currentIndex > 2) list.scrollToItem(currentIndex - 2) }
    // Die Auswahl zählt Zeilen. Ändert sich die Liste, stimmt sie nicht mehr.
    LaunchedEffect(entries) { if (picking.rows.isNotEmpty()) picking.finish() }
    val searching = search.isNotBlank()
    // Jede Zeile behält ihre Nummer in der ganzen Liste, damit Abspielen und Entfernen den richtigen Titel treffen.
    val rows = remember(shown, search) { shown.withIndex().filter { (_, it) -> it.entry.matches(search) } }
    LaunchedEffect(search) { if (searching) list.scrollToItem(0) }
    ListWell(modifier, list, if (entries.isEmpty()) empty else "Nichts gefunden zu «${search.trim()}».".takeIf { rows.isEmpty() }) {
        items(rows, key = { (_, item) -> item.key }) { (index, item) ->
            ReorderableItem(reorder, item.key) { dragging ->
                val actions = listOfNotNull(
                    CustomAccessibilityAction("Nach oben") { onMove(index, index - 1); true }.takeIf { index > 0 && !searching },
                    CustomAccessibilityAction("Nach unten") { onMove(index, index + 1); true }.takeIf { index < shown.lastIndex && !searching },
                )
                TrackRow(
                    index + 1, lineOf(item.entry.title, item.entry.artist), item.entry.durationMs, item.key == playing,
                    { if (picking.active) picking.toggle(index) else onPlay(index) },
                    Modifier.longPressDraggableHandle(
                        enabled = !picking.active && !searching,
                        onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onDragStopped = {
                            val from = original.indexOfFirst { it.key == item.key }
                            val to = shown.indexOfFirst { it.key == item.key }
                            if (from >= 0 && to >= 0 && from != to) move(from, to)
                        },
                    ).testTag("Zeile ${item.entry.title}").semantics { customActions = actions },
                    picked = index in picking.rows, lifted = dragging,
                ) { Spacer(Modifier.width(6.dp)) }
            }
        }
    }
}

/** Unter einer Liste: links Tasten, rechts Anzahl und Spielzeit. */
@Composable
fun ListFooter(entries: List<QueueEntry>, keys: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().height(34.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically,
) {
    keys()
    // Die Zeit steht nur da, wenn alle Längen bekannt sind.
    val total = remember(entries) { if (entries.any { it.durationMs <= 0 }) 0 else entries.sumOf { it.durationMs } }
    val count = "${entries.size.toString().padStart(2, '0')} ${if (entries.size == 1) "TRACK" else "TRACKS"}"
    Txt(if (total > 0) "$count — ${formatTime(total)}" else count, Modifier.weight(1f), Skin.textDim, 11.5.sp, align = TextAlign.End, fit = true)
}

@Composable
fun FooterKey(text: String, onClick: () -> Unit, enabled: Boolean = true, active: Boolean = false, description: String = text) =
    TextKey(text, onClick, Modifier.width(if (text.length > 4) 58.dp else 46.dp).fillMaxHeight(), enabled, active, description = description)

fun QueueEntry.matches(search: String) = LibraryIndex.matches(search, title, artist, album)

private data class NumberedEntry(val key: String, val entry: QueueEntry)

/** Derselbe Titel darf mehrmals vorkommen, braucht aber jedes Mal einen eigenen Schlüssel. */
private fun numbered(entries: List<QueueEntry>): List<NumberedEntry> {
    val seen = HashMap<String, Int>()
    return entries.map { entry -> NumberedEntry("${seen.merge(entry.uri, 1, Int::plus)} ${entry.uri}", entry) }
}

private fun numberedKey(entries: List<QueueEntry>, index: Int): String? {
    val uri = entries.getOrNull(index)?.uri ?: return null
    return "${(0..index).count { entries[it].uri == uri }} $uri"
}
