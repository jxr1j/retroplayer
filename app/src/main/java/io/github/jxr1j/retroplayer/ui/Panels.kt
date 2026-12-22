package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import io.github.jxr1j.retroplayer.playback.EqPreset
import io.github.jxr1j.retroplayer.playback.Equalizer
import io.github.jxr1j.retroplayer.playback.Settings

/** Position im Titel. Während des Ziehens zeigt [onPreview] die Zielstelle, gesprungen wird beim Loslassen. */
@Composable
fun PositionSlider(ui: PlayerUi, positionMs: Long, settings: Settings, onPreview: (Long?) -> Unit, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val duration = ui.durationMs
    val loop = settings.loop?.takeIf { settings.advanced && it.uri == ui.uri }
    Slider(
        value = dragged ?: if (duration > 0) positionMs.toFloat() / duration else 0f,
        onChange = { dragged = it; onPreview((it * duration).toLong()) },
        description = "Position",
        valueText = "${formatTime(positionMs)} von ${formatTime(duration)}",
        modifier = modifier,
        enabled = duration > 0,
        marks = if (duration > 0) listOfNotNull(loop?.startMs, loop?.endMs).map { it.toFloat() / duration } else emptyList(),
        onFinished = {
            dragged?.let { onSeek((it * duration).toLong()) }
            dragged = null
            onPreview(null)
        },
        onTap = { onSeek((it * duration).toLong()) },
    )
}

/** Links die Lautstärke des Handys, rechts das Tempo. */
@Composable
fun VolumeAndTempo(ui: PlayerUi, speed: Int, onVolume: (Int) -> Unit, onSpeed: (Int) -> Unit, modifier: Modifier = Modifier) =
    Row(modifier, Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        Box {
            SymbolIcon(Symbol.SPEAKER, size = 14.dp, color = Skin.textDim)
            SymbolIcon(Symbol.SPEAKER_WAVES, size = 14.dp, color = Skin.textDim)
        }
        VolumeSlider(ui, onVolume, Modifier.weight(1f).fillMaxHeight())
        SymbolIcon(Symbol.BARS, size = 13.dp, color = Skin.textDim)
        Spacer(Modifier.width(3.dp))
        SymbolIcon(Symbol.DIAL, size = 14.dp, color = Skin.textDim)
        Slider(
            value = fraction(speed, Settings.MIN_SPEED, Settings.MAX_SPEED),
            onChange = { onSpeed(valueAt(it, Settings.MIN_SPEED, Settings.MAX_SPEED)) },
            description = "Tempo", valueText = Settings.formatSpeed(speed) + " fach",
            modifier = Modifier.weight(1f).fillMaxHeight(),
            onDoubleTap = { onSpeed(Settings.NORMAL_SPEED) },
        )
        SymbolIcon(Symbol.GAUGE, size = 14.dp, color = Skin.textDim)
    }

@Composable
private fun VolumeSlider(ui: PlayerUi, onVolume: (Int) -> Unit, modifier: Modifier) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val level = if (ui.maxVolume > 0) ui.volume.toFloat() / ui.maxVolume else 0f
    val set = { to: Float -> Math.round(to * ui.maxVolume).let { if (it != ui.volume) onVolume(it) } }
    Slider(
        value = dragged ?: level,
        onChange = { dragged = it; set(it) },
        description = "Lautstärke", valueText = "${Math.round(level * 100)} Prozent",
        modifier = modifier, enabled = ui.maxVolume > 0,
        onFinished = { dragged = null }, onTap = set,
    )
}

/** Das Tempo auf 0.01 genau, dazu vier feste Werte. [onEdit] öffnet die Eingabe als Zahl. */
@Composable
fun TempoRow(speed: Int, onSpeed: (Int) -> Unit, onStep: (Int) -> Unit, onEdit: () -> Unit, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(6.dp)) {
    TextKey("−", { onStep(-1) }, Modifier.width(38.dp).fillMaxHeight(), size = 17.sp, description = "Langsamer um 0.01")
    Box(
        Modifier.width(62.dp).fillMaxHeight().well()
            .combinedClickable(
                remember { MutableInteractionSource() }, indication = null,
                onClickLabel = "Tempo als Zahl eingeben", onDoubleClick = { onSpeed(Settings.NORMAL_SPEED) }, onClick = onEdit,
            )
            .semantics { contentDescription = "Tempo ${Settings.formatSpeed(speed)} fach" },
        Alignment.Center,
    ) { Txt(Settings.formatSpeed(speed) + "×", color = Skin.lime, size = 15.sp, weight = FontWeight.SemiBold) }
    TextKey("+", { onStep(1) }, Modifier.width(38.dp).fillMaxHeight(), size = 17.sp, description = "Schneller um 0.01")
    KeyGroup(
        SPEED_PRESETS.map { preset -> GroupKey(Settings.formatSpeed(preset), { onSpeed(preset) }, 1f, speed == preset, 11.5.sp) },
        Modifier.weight(1f).fillMaxHeight(),
    )
}

private val SPEED_PRESETS = listOf(75, 100, 125, 150)

/** Die Tasten, daneben Zufall und Wiederholen als Schalter. */
@Composable
fun Transport(ui: PlayerUi, player: PlayerViewModel, onEject: () -> Unit, modifier: Modifier = Modifier) = Row(modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
    KeyGroup(
        listOf(
            GroupKey("Zurück", player::previous) { SymbolIcon(Symbol.PREVIOUS, size = 19.dp) },
            GroupKey("Wiedergabe", player::resume) { SymbolIcon(Symbol.PLAY, size = 16.dp) },
            GroupKey("Pause", player::togglePause) { SymbolIcon(Symbol.PAUSE, size = 16.dp) },
            GroupKey("Stopp", player::stopPlaying) { SymbolIcon(Symbol.STOP, size = 16.dp) },
            GroupKey("Weiter", player::next) { SymbolIcon(Symbol.NEXT, size = 19.dp) },
        ),
        Modifier.weight(5f).fillMaxHeight(),
    )
    Spacer(Modifier.width(7.dp))
    Key(onEject, Modifier.weight(1f).fillMaxHeight(), "Ordner wählen") { SymbolIcon(Symbol.EJECT, size = 16.dp) }
    Spacer(Modifier.width(10.dp))
    Column {
        Toggle("SHUFFLE", ui.shuffle, { player.toggleShuffle() }, Modifier.weight(1f), "Zufall", size = 10.5.sp)
        val (repeat, label) = when (ui.repeatMode) {
            Player.REPEAT_MODE_ALL -> "alle" to "REPEAT"
            Player.REPEAT_MODE_ONE -> "einer" to "REPEAT 1"
            else -> "aus" to "REPEAT"
        }
        Toggle(label, ui.repeatMode != Player.REPEAT_MODE_OFF, { player.cycleRepeat() }, Modifier.weight(1f), "Wiederholen", repeat, 10.5.sp)
    }
    Spacer(Modifier.width(7.dp))
    SymbolIcon(Symbol.APERTURE, size = 20.dp, color = Skin.textDim)
}

/** Wie gross ein Fenster gerade ist. */
enum class Fold { NORMAL, ROLLED, LARGE }

private enum class AdvancedTab(val label: String, val title: String) { SOUND("TON", "YUAMP TONHÖHE"), LOOP("A-B", "YUAMP A-B"), EQUALIZER("EQ", "YUAMP EQUALIZER") }

/** Das Fenster hinter dem Schalter ADV. */
@Composable
fun AdvancedWindow(
    ui: PlayerUi, settings: Settings, onChange: ((Settings) -> Settings) -> Unit, exactPosition: () -> Long, onMessage: (String) -> Unit,
    fold: Fold, onFold: (Fold) -> Unit, modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(AdvancedTab.EQUALIZER) }
    Window(
        open.title, modifier,
        bar = {
            KeyGroup(
                AdvancedTab.entries.map { tab ->
                    val inUse = when (tab) {
                        AdvancedTab.SOUND -> !settings.keepPitch || settings.semitones != 0
                        AdvancedTab.LOOP -> settings.audibleLoop(ui.uri) != null
                        AdvancedTab.EQUALIZER -> settings.equalizerOn && (settings.preamp != 0 || settings.equalizer.any { it != 0 })
                    }
                    GroupKey(tab.label, { open = tab; if (fold == Fold.ROLLED) onFold(Fold.NORMAL) }, 1f, tab == open, 10.5.sp, "${tab.label}${if (inUse) ", aktiv" else ""}", dot = inUse)
                },
                Modifier.width(120.dp).height(27.dp),
            )
            Spacer(Modifier.width(4.dp))
            FoldButtons("Erweitertes Fenster", fold, onFold) { onChange { it.copy(advanced = false) } }
        },
        content = if (fold == Fold.ROLLED) null else ({
            Box(Modifier.fillMaxWidth().height(if (fold == Fold.LARGE) 236.dp else 142.dp).padding(horizontal = 12.dp, vertical = 10.dp)) {
                when (open) {
                    AdvancedTab.SOUND -> SoundControls(settings, onChange)
                    AdvancedTab.LOOP -> LoopControls(ui, settings, onChange, exactPosition, onMessage)
                    AdvancedTab.EQUALIZER -> EqualizerControls(settings, onChange)
                }
            }
        }),
    )
}

/** Einklappen, vergrössern und schliessen. */
@Composable
fun FoldButtons(name: String, fold: Fold, onFold: (Fold) -> Unit, onClose: () -> Unit) {
    WindowButton(Symbol.MINIMIZE, "$name ${if (fold == Fold.ROLLED) "ausklappen" else "einklappen"}") { onFold(if (fold == Fold.ROLLED) Fold.NORMAL else Fold.ROLLED) }
    WindowButton(Symbol.MAXIMIZE, "$name ${if (fold == Fold.LARGE) "verkleinern" else "vergrössern"}") { onFold(if (fold == Fold.LARGE) Fold.NORMAL else Fold.LARGE) }
    WindowButton(Symbol.CLOSE, "$name schliessen", onClick = onClose)
}

@Composable
private fun SoundControls(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) = Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
    Row(Modifier.fillMaxWidth().height(40.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Toggle("TONHÖHE BEIBEHALTEN", settings.keepPitch, { on -> onChange { it.copy(keepPitch = on) } }, Modifier.fillMaxHeight(), "Tonhöhe beibehalten")
        if (!settings.keepPitch) {
            Box(Modifier.background(Skin.orange, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                Txt("KASSETTE", color = Skin.well, size = 10.sp, weight = FontWeight.SemiBold)
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(38.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        TextKey("−", { onChange { it.withSemitones(it.semitones - 1) } }, Modifier.width(40.dp).fillMaxHeight(), size = 17.sp, description = "Einen Halbton tiefer")
        Slider(
            value = fraction(settings.semitones, -Settings.MAX_SEMITONES, Settings.MAX_SEMITONES),
            onChange = { at -> onChange { it.withSemitones(valueAt(at, -Settings.MAX_SEMITONES, Settings.MAX_SEMITONES)) } },
            description = "Tonhöhe", valueText = "${settings.semitones} Halbtöne",
            modifier = Modifier.weight(1f).fillMaxHeight(),
            onDoubleTap = { onChange { it.withSemitones(0) } },
        )
        TextKey("+", { onChange { it.withSemitones(it.semitones + 1) } }, Modifier.width(40.dp).fillMaxHeight(), size = 17.sp, description = "Einen Halbton höher")
        Box(Modifier.width(66.dp).fillMaxHeight().well(), Alignment.Center) {
            Txt(signed(settings.semitones) + " HT", color = Skin.lime, size = 15.sp, weight = FontWeight.SemiBold)
        }
    }
}

private fun signed(value: Int) = (if (value > 0) "+" else "") + value.toString().replace('-', '−')

@Composable
private fun LoopControls(
    ui: PlayerUi, settings: Settings, onChange: ((Settings) -> Settings) -> Unit, exactPosition: () -> Long, onMessage: (String) -> Unit,
) = Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
    val uri = ui.uri
    val loop = settings.loop?.takeIf { it.uri == uri }
    Row(Modifier.height(56.dp), Arrangement.spacedBy(7.dp)) {
        PointKey("A", loop?.startMs, "Startpunkt hier setzen", uri != null, Modifier.weight(1f).fillMaxHeight()) {
            if (uri != null) exactPosition().let { now -> onChange { it.withLoopStart(uri, now) } }
        }
        PointKey("B", loop?.endMs, "Endpunkt hier setzen", uri != null, Modifier.weight(1f).fillMaxHeight()) {
            if (uri != null) {
                val now = exactPosition()
                onChange { it.withLoopEnd(uri, now, ui.durationMs) }
                if (now < (loop?.startMs ?: 0) + Settings.MIN_LOOP_MS) onMessage("B muss nach A liegen.")
            }
        }
        TextKey("LÖSCHEN", { onChange { it.copy(loop = null) } }, Modifier.width(86.dp).fillMaxHeight(), enabled = loop != null)
    }
    Txt(
        when {
            uri == null -> "Spiele zuerst einen Titel ab."
            loop == null -> "Tippe am Anfang des Abschnitts auf A, am Ende auf B."
            !loop.isComplete -> "Tippe am Ende des Abschnitts auf B."
            else -> "Der Abschnitt läuft endlos."
        },
        Modifier.fillMaxWidth(), Skin.textDim, 12.sp, maxLines = 2,
    )
}

@Composable
private fun PointKey(name: String, positionMs: Long?, description: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Key(onClick, modifier, description, enabled) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(name, color = Skin.textSoft, size = 14.sp, weight = FontWeight.SemiBold)
            Txt(positionMs?.let(::formatTimeExact) ?: "–:––", color = if (positionMs != null) Skin.lime else Skin.textDim, size = 13.sp, weight = FontWeight.Medium)
        }
    }

@Composable
private fun EqualizerControls(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(69.dp).fillMaxHeight()) {
            TextKey("PRESETS", { choosing = true }, Modifier.width(66.dp).height(34.dp), size = 11.sp)
            Spacer(Modifier.weight(1f))
            Toggle("ON", settings.equalizerOn, { on -> onChange { it.copy(equalizerOn = on) } }, Modifier.width(66.dp).height(34.dp), "Equalizer")
            Toggle("AUTO", settings.equalizerAuto, { on -> onChange { it.copy(equalizerAuto = on) } }, Modifier.width(66.dp).height(34.dp), "Lautstärke ausgleichen")
        }
        val lit = Modifier.alpha(if (settings.equalizerOn) 1f else 0.4f)
        Box(Modifier.weight(1f).fillMaxHeight().then(lit)) {
            EqualizerCurve(settings.equalizer, Modifier.fillMaxSize().padding(bottom = LABEL_HEIGHT))
            Row(Modifier.fillMaxSize()) {
                Equalizer.FREQUENCIES.forEachIndexed { band, hertz ->
                    LabelledFader(
                        if (hertz < 1000) "${hertz}Hz" else "${hertz / 1000}kHz", "$hertz Hertz", settings.equalizer[band],
                        { gain -> onChange { it.copy(equalizer = it.equalizer.toMutableList().apply { set(band, gain) }) } }, Modifier.weight(1f),
                    )
                }
            }
        }
        Box(Modifier.padding(start = 6.dp).width(37.dp).fillMaxHeight().then(lit)) {
            ZeroLine(Modifier.fillMaxSize().padding(bottom = LABEL_HEIGHT))
            LabelledFader("PREAMP", "Vorverstärker", settings.preamp, { gain -> onChange { it.copy(preamp = gain) } }, Modifier.fillMaxWidth())
        }
    }
    if (choosing) {
        ActionMenu("Klang wählen", EqPreset.entries.map { MenuAction(it.label, settings.equalizer == it.gains) { onChange { old -> old.copy(equalizer = it.gains) } } }) { choosing = false }
    }
}

@Composable
private fun LabelledFader(label: String, description: String, gain: Int, onGain: (Int) -> Unit, modifier: Modifier) = Column(modifier) {
    Fader(gain, Equalizer.MAX_GAIN_DB, onGain, description, Modifier.fillMaxWidth().weight(1f))
    Box(Modifier.fillMaxWidth().height(LABEL_HEIGHT), Alignment.BottomCenter) { Txt(label, Modifier.wrapContentWidth(unbounded = true), Skin.textDim, if (label.length > 5) 8.5.sp else 6.6.sp) }
}

private val LABEL_HEIGHT: Dp = 15.dp

@Composable
private fun ZeroLine(modifier: Modifier) = Canvas(modifier.clearAndSetSemantics { }) { drawRect(Skin.line, Offset(0f, size.height / 2), Size(size.width, 1.dp.toPx())) }

/** Die Linie, die hinter den Griffen von Band zu Band läuft. */
@Composable
private fun EqualizerCurve(gains: List<Int>, modifier: Modifier) = Canvas(modifier.clearAndSetSemantics { }) {
    drawRect(Skin.line, Offset(0f, size.height / 2), Size(size.width, 1.dp.toPx()))
    val points = gains.mapIndexed { band, gain -> Offset(size.width * (band + 0.5f) / gains.size, faderY(gain, Equalizer.MAX_GAIN_DB, size.height)) }
    val curve = Path().apply {
        moveTo(points[0].x, points[0].y)
        // Weiche Kurve: Jede Stelle verläuft parallel zur Verbindung ihrer Nachbarn.
        for (i in 0 until points.lastIndex) {
            val before = points[(i - 1).coerceAtLeast(0)]
            val after = points[(i + 2).coerceAtMost(points.lastIndex)]
            val control1 = points[i] + (points[i + 1] - before) / 6f
            val control2 = points[i + 1] - (after - points[i]) / 6f
            cubicTo(control1.x, control1.y, control2.x, control2.y, points[i + 1].x, points[i + 1].y)
        }
    }
    drawPath(curve, Skin.curve, style = Stroke(1.5.dp.toPx()))
}

private fun fraction(value: Int, min: Int, max: Int) = (value - min).toFloat() / (max - min)

private fun valueAt(fraction: Float, min: Int, max: Int) = min + Math.round(fraction * (max - min))
