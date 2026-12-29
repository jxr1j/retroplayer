package io.github.jxr1j.retroplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.playback.Design

enum class Tab(val label: String) { QUEUE("LISTE"), FOLDERS("ORDNER"), TITLES("TITEL"), ALBUMS("ALBEN"), ARTISTS("INTERPRETEN"), PLAYLISTS("PLAYLISTS"), YOUTUBE("YOUTUBE") }

/** Was die Knöpfe in der Titelleiste des Players mit der App selbst tun. */
interface AppWindow {
    /** In den Hintergrund, die Musik spielt weiter. */
    fun minimize()

    /** Mit oder ohne die Leisten von Android. */
    fun setFullscreen(on: Boolean)

    /** Schliesst die App ganz. */
    fun close()
}

/**
 * Der ganze Bildschirm: Player, erweiterte Funktionen und Liste als drei Fenster untereinander.
 * Mit [wide] steht die Liste rechts neben den anderen beiden, für breite Fenster am Computer.
 * Gibt es nur ein Design, fehlt der Knopf zum Wechseln.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(app: App, player: PlayerViewModel, version: String, window: AppWindow, designs: List<Design> = Design.entries, wide: Boolean = false) {
    val ui by player.ui.collectAsStateWithLifecycle()
    val position by player.position.collectAsStateWithLifecycle()
    val message by player.message.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val look = remember(settings.design) { lookOf(settings.design).also { Skin.look = it } }
    var choosingDesign by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(Tab.FOLDERS) }
    var listFold by rememberSaveable { mutableStateOf(Fold.NORMAL) }
    var advancedFold by rememberSaveable { mutableStateOf(Fold.NORMAL) }
    var fullscreen by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Long?>(null) }
    var findingFiles by rememberSaveable { mutableStateOf(false) }
    var editingSpeed by rememberSaveable { mutableStateOf(false) }
    val pickFolder = rememberFolderPicker(app, player)
    val setSpeed = { speed: Int -> app.settings.update { it.withSpeed(speed) } }

    // Mit offener Tastatur oder grosser Liste bleiben vom Player nur Titelleiste und Tasten.
    val compact = !wide && (WindowInsets.isImeVisible || listFold == Fold.LARGE)

    // Statt sich zu beenden, geht die App in den Hintergrund. Sonst verlöre sie den Zugriff auf Dateien aus «Öffnen mit».
    BackHandler(onBack = window::minimize)
    BackHandler(findingFiles) { findingFiles = false }

    val playerWindows: @Composable () -> Unit = {
        Window(
            "YUAMP v$version",
            // Ist es eng, etwa mit Tastatur, zählt der Platz mehr als die Figur.
            if (compact) Modifier else Modifier.padding(top = look.headroom),
            WindowKind.PLAYER,
            bar = {
                if (designs.size > 1) WindowButton(Symbol.PALETTE, "Design wählen", 14.dp, framed = false) { choosingDesign = true }
                WindowButton(Symbol.SEARCH, "Datei suchen", 13.dp, findingFiles, framed = false) {
                    findingFiles = !findingFiles
                    if (findingFiles && listFold == Fold.ROLLED) listFold = Fold.NORMAL
                }
                Spacer(Modifier.width(8.dp))
                Toggle("ADV", settings.advanced, { on -> app.settings.update { it.copy(advanced = on) } }, Modifier.fillMaxHeight().padding(end = 8.dp), "Erweiterte Funktionen", pill = look.advPill, look = look.advToggle)
                WindowButton(Symbol.MINIMIZE, "In den Hintergrund", onClick = window::minimize)
                WindowButton(Symbol.MAXIMIZE, "Vollbild") { fullscreen = !fullscreen; window.setFullscreen(fullscreen) }
                WindowButton(Symbol.CLOSE, "Beenden") { player.stopPlaying(); window.close() }
            },
        ) {
            if (!compact) {
                Column(Modifier.meshBehindDisplay().padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 9.dp)) {
                    val slider: @Composable (Modifier) -> Unit = { PositionSlider(ui, position, settings, { preview = it }, player::seekTo, it) }
                    if (look.display.stacked) StackedDisplay(ui, preview ?: position, message, app.spectrum, Modifier.fillMaxWidth(), slider)
                    else {
                        PlayerDisplay(ui, preview ?: position, message, app.spectrum, Modifier.fillMaxWidth())
                        slider(Modifier.padding(top = 3.dp).fillMaxWidth().height(28.dp))
                    }
                    VolumeAndTempo(ui, settings.speed, player::setVolume, setSpeed, Modifier.fillMaxWidth().height(30.dp))
                    TempoRow(settings.speed, setSpeed, { step -> app.settings.update { it.withSpeed(it.speed + step) } }, { editingSpeed = true }, Modifier.padding(top = 4.dp).fillMaxWidth().height(34.dp))
                }
                Seam(soft = true)
            }
            Transport(ui, player, pickFolder, Modifier.padding(horizontal = 12.dp, vertical = 9.dp).fillMaxWidth())
        }
        if (settings.advanced && !compact) {
            AdvancedWindow(ui, settings, app.settings::update, player::exactPosition, player::say, advancedFold, { advancedFold = it })
        }
    }
    val listWindow: @Composable (Modifier) -> Unit = { room ->
        Window(
            when {
                findingFiles -> "YUAMP SUCHE"
                tab == Tab.QUEUE -> "YUAMP PLAYLIST"
                tab == Tab.YOUTUBE -> "YUAMP DOWNLOAD"
                else -> "YUAMP BIBLIOTHEK"
            },
            if (listFold == Fold.ROLLED) Modifier else room,
            bar = { FoldButtons("Liste", listFold, { listFold = it }) { if (findingFiles) findingFiles = false else if (tab == Tab.QUEUE) listFold = Fold.ROLLED else tab = Tab.QUEUE } },
            content = if (listFold == Fold.ROLLED) null else ({
                Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 9.dp), Arrangement.spacedBy(8.dp)) {
                    KeyGroup(
                        // Breite nach Wortlänge, damit alle Reiter in eine Zeile passen.
                        Tab.entries.map { GroupKey(it.label, { tab = it; findingFiles = false }, it.label.length + 2.5f, tab == it && !findingFiles, 9.5.sp) },
                        Modifier.fillMaxWidth().height(34.dp), Role.TAB,
                    )
                    Browser(app, player, ui, tab, { tab = it }, pickFolder, Modifier.fillMaxWidth().weight(1f), findingFiles)
                }
            }),
        )
    }
    val frame = Modifier.fillMaxSize().background(look.ground).tiled(look.groundTile).safeDrawingPadding().imePadding().padding(horizontal = 8.dp, vertical = 4.dp)
    if (wide) {
        Row(frame, Arrangement.spacedBy(7.dp)) {
            Column(Modifier.width(PLAYER_WIDTH).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.spacedBy(7.dp)) { playerWindows() }
            Column(Modifier.weight(1f).fillMaxHeight()) { listWindow(Modifier.weight(1f)) }
        }
    } else {
        Column(frame, Arrangement.spacedBy(7.dp)) {
            playerWindows()
            listWindow(Modifier.weight(1f))
        }
    }
    // Bewusst hier und nicht in der Tempo-Zeile: Die verschwindet, sobald die Tastatur erscheint.
    if (choosingDesign) {
        ActionMenu("Design", designs.map { MenuAction(it.label, it == settings.design) { app.settings.update { old -> old.copy(design = it) } } }) { choosingDesign = false }
    }
    if (editingSpeed) SpeedDialog(settings.speed, { editingSpeed = false }, setSpeed)
}

/** Breite der linken Spalte, wenn die Liste daneben steht. Entspricht etwa einem Handy. */
val PLAYER_WIDTH = 410.dp

/** Das Gitter hinter den oberen zwei Dritteln der Anzeigen, falls das Design eines hat. */
@Composable
private fun Modifier.meshBehindDisplay(): Modifier {
    val tile = Skin.look.displayTile ?: return this
    val mesh = ImageBitmap.imageResource(tile)
    val brush = remember(mesh) { ShaderBrush(ImageShader(mesh, TileMode.Repeated, TileMode.Repeated)) }
    return drawBehind { drawRect(brush, size = Size(size.width, 78.dp.toPx())) }
}

/** Kopfzeile einer Unteransicht mit Zurück-Knopf. */
@Composable
fun SubHeader(title: String, onBack: () -> Unit, onPlay: (() -> Unit)?) {
    BackHandler(onBack = onBack)
    Row(Modifier.fillMaxWidth().height(38.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Key(onBack, Modifier.width(46.dp).fillMaxHeight(), "Zurück zur Übersicht") { KeySymbol(Symbol.BACK, size = 15.dp) }
        Txt(title.uppercase(), Modifier.weight(1f), size = 15.sp, weight = FontWeight.SemiBold, fixed = false)
        if (onPlay != null) Key(onPlay, Modifier.width(46.dp).fillMaxHeight(), "Alles abspielen") { KeySymbol(Symbol.PLAY, size = 15.dp) }
    }
}
