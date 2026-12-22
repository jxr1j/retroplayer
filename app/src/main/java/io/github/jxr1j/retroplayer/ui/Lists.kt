package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jxr1j.retroplayer.library.Track
import io.github.jxr1j.retroplayer.library.moved
import io.github.jxr1j.retroplayer.playback.QueueEntry
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Eine Zeile für einen Ordner, ein Album oder eine Playlist. Rechts ist Platz für Knöpfe. */
@Composable
fun ListRow(title: String, detail: String, icon: Pixels, onClick: () -> Unit, detailColor: Color = Retro.listDim, buttons: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 54.dp).padding(start = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    PixelIcon(icon, Modifier.padding(end = 10.dp), 14.dp, Retro.listDim)
    Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
        ScreenText(title, size = 21.sp)
        if (detail.isNotEmpty()) ScreenText(detail, color = detailColor, size = 17.sp)
    }
    buttons()
}

/** Ein Titel: «4. Interpret - Titel», rechts die Spielzeit. Der laufende leuchtet weiss. */
@Composable
fun TrackRow(number: Int, line: String, durationMs: Long, current: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, buttons: @Composable () -> Unit) = Row(
    modifier.fillMaxWidth().clickable(onClick = onClick).semantics { selected = current }.heightIn(min = TRACK_ROW).padding(start = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val color = if (current) Retro.listCurrent else Retro.listText
    ScreenText("$number. $line", Modifier.weight(1f), color)
    if (durationMs > 0) ScreenText(formatTime(durationMs), Modifier.padding(start = 8.dp), color)
    buttons()
}

val TRACK_ROW = 42.dp

/** Flacher Knopf am Ende einer Zeile. */
@Composable
fun RowButton(icon: Symbol, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, iconSize: Dp = 16.dp) = Box(
    modifier.width(40.dp).height(TRACK_ROW).clickable(onClickLabel = description, onClick = onClick).semantics { contentDescription = description },
    Alignment.Center,
) { SymbolIcon(icon, size = iconSize, color = Retro.labelDim) }

/** Dunkles Fenster mit einer Liste und einem Rollbalken. */
@Composable
fun ListWell(modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(), empty: String? = null, content: LazyListScope.() -> Unit) =
    Row(modifier.bevel(raised = false, face = Retro.well).padding(3.dp)) {
        if (empty != null) {
            Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) { ScreenText(empty, color = Retro.listDim, maxLines = 10, align = TextAlign.Center) }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), state, content = content)
            Scrollbar(state)
        }
    }

/** Rollbalken zum Ziehen. Bei langen Listen kommt man damit schnell ans Ende. */
@Composable
private fun Scrollbar(state: LazyListState) {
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
        Modifier.width(20.dp).fillMaxHeight()
            .pointerInput(state) {
                var place = 0f
                detectVerticalDragGestures(onDragStart = { place = current.toFloat() }) { event, amount ->
                    event.consume()
                    place = (place + amount / (size.height - SCROLL_THUMB.toPx()) * last).coerceIn(0f, last.toFloat())
                    scope.launch { state.scrollToItem(Math.round(place)) }
                }
            }
            .drawBehind {
                drawRect(Retro.faceTop)
                val thumb = SCROLL_THUMB.toPx()
                val at = if (state.canScrollForward) first.toFloat() / last else 1f
                val width = 11.dp.toPx()
                translate((size.width - width) / 2, at.coerceIn(0f, 1f) * (size.height - thumb)) { drawGold(Size(width, thumb)) }
            },
    )
}

private val SCROLL_THUMB = 36.dp

/** Titel aus der Bibliothek. Antippen spielt die ganze Ansicht ab diesem Titel. */
fun LazyListScope.trackRows(tracks: List<Track>, playingUri: String?, line: (Track) -> String, onPlay: (Int) -> Unit, onMenu: (Track) -> Unit) =
    itemsIndexed(tracks, key = { _, track -> track.uri }) { index, track ->
        TrackRow(index + 1, line(track), track.tags?.durationMs ?: 0, track.uri == playingUri, { onPlay(index) }) {
            RowButton(Symbol.MENU, "Aktionen für ${track.title}", { onMenu(track) })
        }
    }

/** Eine Liste zum Umsortieren: Am Griff ziehen verschiebt, das Kreuz entfernt. */
@Composable
fun ReorderableEntries(
    entries: List<QueueEntry>, currentIndex: Int, onPlay: (Int) -> Unit, onRemove: (Int) -> Unit, onMove: (Int, Int) -> Unit,
    modifier: Modifier = Modifier, empty: String,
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
    ListWell(modifier, list, empty.takeIf { entries.isEmpty() }) {
        itemsIndexed(shown, key = { _, item -> item.key }) { index, item ->
            ReorderableItem(reorder, item.key) { dragging ->
                val actions = listOfNotNull(
                    CustomAccessibilityAction("Nach oben") { onMove(index, index - 1); true }.takeIf { index > 0 },
                    CustomAccessibilityAction("Nach unten") { onMove(index, index + 1); true }.takeIf { index < shown.lastIndex },
                )
                TrackRow(
                    index + 1, lineOf(item.entry.title, item.entry.artist), item.entry.durationMs, item.key == playing, { onPlay(index) },
                    Modifier.then(if (dragging) Modifier.bevel() else Modifier).semantics { customActions = actions },
                ) {
                    RowButton(Symbol.CLOSE, "${item.entry.title} entfernen", { onRemove(index) }, iconSize = 12.dp)
                    Box(
                        Modifier.width(42.dp).height(TRACK_ROW).draggableHandle(
                            onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                            onDragStopped = {
                                val from = original.indexOfFirst { it.key == item.key }
                                val to = shown.indexOfFirst { it.key == item.key }
                                if (from >= 0 && to >= 0 && from != to) move(from, to)
                            },
                        ).testTag("Griff ${item.entry.title}"),
                        Alignment.Center,
                    ) { SymbolIcon(Symbol.HANDLE, size = 18.dp, color = Retro.label) }
                }
            }
        }
    }
}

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
