package io.github.jxr1j.retroplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jxr1j.retroplayer.App

enum class Tab(val label: String) { QUEUE("Liste"), FOLDERS("Ordner"), TITLES("Titel"), ALBUMS("Alben"), ARTISTS("Interpreten"), PLAYLISTS("Playlists") }

/** Der ganze Bildschirm: Anzeige oben, Liste in der Mitte, Bedienung unten beim Daumen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(app: App, player: PlayerViewModel, onLeave: () -> Unit) {
    val ui by player.ui.collectAsStateWithLifecycle()
    val position by player.position.collectAsStateWithLifecycle()
    val message by player.message.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.FOLDERS) }
    var preview by remember { mutableStateOf<Long?>(null) }
    var editingSpeed by rememberSaveable { mutableStateOf(false) }
    val typing = WindowInsets.isImeVisible
    val setSpeed = { speed: Int -> app.settings.update { it.withSpeed(speed) } }

    // Statt sich zu beenden, geht die App in den Hintergrund. Sonst verlöre sie den Zugriff auf Dateien aus «Öffnen mit».
    BackHandler(onBack = onLeave)

    Column(
        Modifier.fillMaxSize().background(Retro.face).safeDrawingPadding().imePadding().padding(horizontal = 8.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(36.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            GoldLines(Modifier.weight(1f))
            Label("YUAMP", size = 16.sp)
            GoldLines(Modifier.weight(1f))
            ToggleSwitch("ADV", settings.advanced, { on -> app.settings.update { it.copy(advanced = on) } }, Modifier.fillMaxHeight(), "Erweiterte Funktionen")
        }
        PlayerDisplay(ui, preview ?: position, message, settings, app.spectrum, player::setVolume, Modifier.fillMaxWidth().semantics { if (message != null) liveRegion = LiveRegionMode.Polite })
        PositionSlider(ui, position, settings, { preview = it }, player::seekTo, Modifier.fillMaxWidth().height(28.dp))
        TitleBar(if (tab == Tab.QUEUE) "WARTESCHLANGE" else "BIBLIOTHEK")

        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
            for (entry in Tab.entries) {
                // Breite nach Wortlänge, damit alle Reiter in eine Zeile passen.
                TextButton(entry.label, { tab = entry }, Modifier.weight(entry.label.length + 2f).height(38.dp), active = tab == entry, lamp = tab == entry, size = 11.sp)
            }
        }
        Browser(app, player, ui, tab, Modifier.fillMaxWidth().weight(1f))

        if (!typing) {
            TempoPanel(settings.speed, setSpeed, { step -> app.settings.update { it.withSpeed(it.speed + step) } }, { editingSpeed = true })
            if (settings.advanced) AdvancedPanel(ui, settings, app.settings::update, player::exactPosition, player::say)
            Transport(ui, player, Modifier.fillMaxWidth().padding(bottom = 6.dp))
        }
    }
    // Bewusst hier und nicht im Tempo-Feld: Das verschwindet, sobald die Tastatur erscheint.
    if (editingSpeed) SpeedDialog(settings.speed, { editingSpeed = false }, setSpeed)
}

/** Kopfzeile einer Unteransicht mit Zurück-Knopf. */
@Composable
fun SubHeader(title: String, onBack: () -> Unit, onPlay: (() -> Unit)?) {
    BackHandler(onBack = onBack)
    Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        MetalButton(onBack, Modifier.width(52.dp).fillMaxHeight(), "Zurück zur Übersicht") { SymbolIcon(Symbol.BACK) }
        ScreenText(title, Modifier.weight(1f), Retro.label, 22.sp)
        if (onPlay != null) MetalButton(onPlay, Modifier.width(52.dp).fillMaxHeight(), "Alles abspielen") { SymbolIcon(Symbol.PLAY) }
    }
}
