package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
    MetalSlider(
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

/** Die Geschwindigkeit, immer sichtbar. [onEdit] öffnet die Eingabe als Zahl. */
@Composable
fun TempoPanel(speed: Int, onSpeed: (Int) -> Unit, onStep: (Int) -> Unit, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    val reset = { onSpeed(Settings.NORMAL_SPEED) }
    Panel("TEMPO", modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StepButton("−", "Langsamer um 0.01", { onStep(-1) }, Modifier.width(46.dp).height(42.dp))
            MetalSlider(
                value = fraction(speed, Settings.MIN_SPEED, Settings.MAX_SPEED),
                onChange = { onSpeed(valueAt(it, Settings.MIN_SPEED, Settings.MAX_SPEED)) },
                description = "Tempo", valueText = Settings.formatSpeed(speed) + " fach",
                modifier = Modifier.weight(1f).height(42.dp),
                tint = Retro.heat(fraction(speed, Settings.MIN_SPEED, Settings.MAX_SPEED)),
                marks = listOf(fraction(Settings.NORMAL_SPEED, Settings.MIN_SPEED, Settings.MAX_SPEED)),
                onDoubleTap = reset,
            )
            StepButton("+", "Schneller um 0.01", { onStep(1) }, Modifier.width(46.dp).height(42.dp))
            Box(
                Modifier.width(78.dp).height(42.dp).bevel(raised = false, face = Retro.lcd)
                    .combinedClickable(
                        remember { MutableInteractionSource() }, indication = null,
                        onClickLabel = "Tempo als Zahl eingeben", onDoubleClick = reset, onClick = onEdit,
                    )
                    .semantics { contentDescription = "Tempo ${Settings.formatSpeed(speed)} fach" },
                Alignment.Center,
            ) { ScreenText(Settings.formatSpeed(speed) + "×", color = Retro.lcdGlow, size = 26.sp, fixed = true) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (preset in SPEED_PRESETS) {
                TextButton(Settings.formatSpeed(preset), { onSpeed(preset) }, Modifier.weight(1f).height(34.dp), active = speed == preset, lamp = speed == preset)
            }
        }
    }
}

private val SPEED_PRESETS = listOf(75, 100, 125, 150)

private enum class AdvancedTab(val label: String, val title: String) { SOUND("Ton", "TONHÖHE"), LOOP("A-B", "A-B-SCHLEIFE"), EQUALIZER("EQ", "EQUALIZER") }

/** Die erweiterten Funktionen hinter dem Schalter ADV. Nochmals auf den Reiter tippen klappt das Feld zu. */
@Composable
fun AdvancedPanel(
    ui: PlayerUi, settings: Settings, onChange: ((Settings) -> Settings) -> Unit, exactPosition: () -> Long, onMessage: (String) -> Unit, modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf<AdvancedTab?>(AdvancedTab.SOUND) }
    Panel(open?.title ?: "ADV", modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (tab in AdvancedTab.entries) {
                val inUse = when (tab) {
                    AdvancedTab.SOUND -> !settings.keepPitch || settings.semitones != 0
                    AdvancedTab.LOOP -> settings.audibleLoop(ui.uri) != null
                    AdvancedTab.EQUALIZER -> settings.equalizer.any { it != 0 }
                }
                MetalButton(
                    { open = tab.takeIf { it != open } }, Modifier.weight(1f).height(36.dp), "${tab.label}${if (inUse) ", aktiv" else ""}", active = tab == open, lamp = inUse,
                ) { ButtonText(tab.label.uppercase()) }
            }
            EqualizerCurve(settings.equalizer, Modifier.weight(1.9f).height(36.dp))
        }
        when (open) {
            AdvancedTab.SOUND -> SoundControls(settings, onChange)
            AdvancedTab.LOOP -> LoopControls(ui, settings, onChange, exactPosition, onMessage)
            AdvancedTab.EQUALIZER -> EqualizerControls(settings, onChange)
            null -> Unit
        }
    }
}

@Composable
private fun SoundControls(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) = Column(Modifier.height(CONTROLS_HEIGHT), Arrangement.SpaceEvenly) {
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        ToggleSwitch("Tonhöhe beibehalten", settings.keepPitch, { on -> onChange { it.copy(keepPitch = on) } }, Modifier.fillMaxHeight())
        Label(if (settings.keepPitch) "" else "KASSETTE", Modifier.weight(1f), Retro.amber, align = TextAlign.End)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StepButton("−", "Einen Halbton tiefer", { onChange { it.withSemitones(it.semitones - 1) } }, Modifier.width(46.dp).height(42.dp))
        MetalSlider(
            value = fraction(settings.semitones, -Settings.MAX_SEMITONES, Settings.MAX_SEMITONES),
            onChange = { at -> onChange { it.withSemitones(valueAt(at, -Settings.MAX_SEMITONES, Settings.MAX_SEMITONES)) } },
            description = "Tonhöhe", valueText = "${settings.semitones} Halbtöne",
            modifier = Modifier.weight(1f).height(42.dp), marks = listOf(0.5f),
            tint = Retro.heat(fraction(settings.semitones, -Settings.MAX_SEMITONES, Settings.MAX_SEMITONES)),
            onDoubleTap = { onChange { it.withSemitones(0) } },
        )
        StepButton("+", "Einen Halbton höher", { onChange { it.withSemitones(it.semitones + 1) } }, Modifier.width(46.dp).height(42.dp))
        Box(Modifier.width(78.dp).height(42.dp).bevel(raised = false, face = Retro.lcd), Alignment.Center) {
            ScreenText((if (settings.semitones > 0) "+" else "") + settings.semitones.toString().replace('-', '−') + " HT", color = Retro.lcdGlow, size = 24.sp, fixed = true)
        }
    }
}

@Composable
private fun LoopControls(
    ui: PlayerUi, settings: Settings, onChange: ((Settings) -> Settings) -> Unit, exactPosition: () -> Long, onMessage: (String) -> Unit,
) = Column(Modifier.height(CONTROLS_HEIGHT), Arrangement.SpaceEvenly) {
    val uri = ui.uri
    val loop = settings.loop?.takeIf { it.uri == uri }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PointButton("A", loop?.startMs, "Startpunkt hier setzen", uri != null, Modifier.weight(1f)) {
            if (uri != null) exactPosition().let { now -> onChange { it.withLoopStart(uri, now) } }
        }
        PointButton("B", loop?.endMs, "Endpunkt hier setzen", uri != null, Modifier.weight(1f)) {
            if (uri != null) {
                val now = exactPosition()
                onChange { it.withLoopEnd(uri, now, ui.durationMs) }
                if (now < (loop?.startMs ?: 0) + Settings.MIN_LOOP_MS) onMessage("B muss nach A liegen.")
            }
        }
        TextButton("Löschen", { onChange { it.copy(loop = null) } }, Modifier.width(84.dp).height(58.dp), enabled = loop != null)
    }
    ScreenText(
        when {
            uri == null -> "Spiele zuerst einen Titel ab."
            loop == null -> "Tippe am Anfang des Abschnitts auf A, am Ende auf B."
            !loop.isComplete -> "Tippe am Ende des Abschnitts auf B."
            else -> "Der Abschnitt läuft endlos."
        },
        Modifier.fillMaxWidth(), Retro.labelDim, 18.sp, maxLines = 2,
    )
}

@Composable
private fun PointButton(name: String, positionMs: Long?, description: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) =
    MetalButton(onClick, modifier.height(58.dp), description, enabled, lamp = positionMs != null) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ButtonText(name, size = 16.sp)
            ButtonText(positionMs?.let(::formatTimeExact) ?: "–:––", size = 16.sp)
        }
    }

@Composable
private fun EqualizerControls(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) = Column(Modifier.height(CONTROLS_HEIGHT), Arrangement.spacedBy(6.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (preset in EqPreset.entries) {
            TextButton(preset.label, { onChange { it.copy(equalizer = preset.gains) } }, Modifier.weight(1f).height(34.dp), active = settings.equalizer == preset.gains, lamp = settings.equalizer == preset.gains, size = 12.sp)
        }
    }
    Row(Modifier.fillMaxWidth().weight(1f)) {
        Column(Modifier.width(38.dp).fillMaxHeight().padding(bottom = FREQUENCY_HEIGHT), Arrangement.SpaceBetween) {
            for (mark in listOf("+${Equalizer.MAX_GAIN_DB} DB", "0 DB", "-${Equalizer.MAX_GAIN_DB} DB")) {
                Box(Modifier.height(FADER_THUMB), Alignment.CenterStart) { Label(mark, color = Retro.amber, size = 8.sp) }
            }
        }
        Equalizer.FREQUENCIES.forEachIndexed { band, frequency ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Fader(
                    settings.equalizer[band], Equalizer.MAX_GAIN_DB,
                    { gain -> onChange { it.copy(equalizer = it.equalizer.toMutableList().apply { set(band, gain) }) } },
                    "$frequency Hertz", Modifier.fillMaxWidth().weight(1f),
                )
                Box(Modifier.height(FREQUENCY_HEIGHT), Alignment.BottomCenter) { Label(if (frequency < 1000) "$frequency" else "${frequency / 1000}K", size = 9.sp) }
            }
        }
    }
}

private val FREQUENCY_HEIGHT = 13.dp

/** Der Verlauf der zehn Bänder als Kurve. */
@Composable
private fun EqualizerCurve(gains: List<Int>, modifier: Modifier) = Canvas(modifier.bevel(raised = false, face = Retro.lcd, edge = 1.5.dp).clearAndSetSemantics { }) {
    val inset = 6.dp.toPx()
    val area = Size(size.width - 2 * inset, size.height - 2 * inset)
    fun point(band: Int) = Offset(inset + area.width * band / (gains.size - 1), inset + area.height * (0.5f - gains[band] / (2f * Equalizer.MAX_GAIN_DB)))
    for (band in gains.indices) drawRect(Retro.light, Offset(point(band).x - 0.5.dp.toPx(), inset / 2), Size(1.dp.toPx(), size.height - inset))
    drawRect(Retro.light, Offset(inset, size.height / 2 - 0.5.dp.toPx()), Size(area.width, 1.dp.toPx()))
    val curve = Path().apply {
        moveTo(point(0).x, point(0).y)
        for (band in 1 until gains.size) {
            val from = point(band - 1)
            val to = point(band)
            val middle = (from.x + to.x) / 2
            cubicTo(middle, from.y, middle, to.y, to.x, to.y)
        }
    }
    drawPath(curve, Brush.verticalGradient(listOf(Retro.heat(1f), Retro.heat(0.5f), Retro.heat(0f)), inset, size.height - inset), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
}

private val CONTROLS_HEIGHT = 124.dp

/** Die Tasten ganz unten, wo der Daumen hinkommt. */
@Composable
fun Transport(ui: PlayerUi, player: PlayerViewModel, modifier: Modifier = Modifier) = Row(modifier.height(56.dp), Arrangement.spacedBy(2.dp)) {
    val key = Modifier.weight(1f).fillMaxHeight()
    MetalButton(player::previous, key, "Zurück") { SymbolIcon(Symbol.PREVIOUS, size = 22.dp) }
    MetalButton(player::resume, key, "Wiedergabe") { SymbolIcon(Symbol.PLAY, size = 24.dp) }
    MetalButton(player::togglePause, key, "Pause") { SymbolIcon(Symbol.PAUSE, size = 22.dp) }
    MetalButton(player::stopPlaying, key, "Stopp") { SymbolIcon(Symbol.STOP, size = 21.dp) }
    MetalButton(player::next, key, "Weiter") { SymbolIcon(Symbol.NEXT, size = 22.dp) }
    Spacer(Modifier.width(4.dp))
    MetalButton(player::toggleShuffle, Modifier.weight(1.3f).fillMaxHeight(), "Zufall: ${if (ui.shuffle) "ein" else "aus"}", lamp = ui.shuffle) { ButtonText("ZUFALL", size = 12.sp) }
    val repeat = when (ui.repeatMode) {
        Player.REPEAT_MODE_ALL -> "alle"
        Player.REPEAT_MODE_ONE -> "einer"
        else -> "aus"
    }
    MetalButton(player::cycleRepeat, key, "Wiederholen: $repeat", lamp = ui.repeatMode != Player.REPEAT_MODE_OFF) {
        SymbolIcon(if (ui.repeatMode == Player.REPEAT_MODE_ONE) Symbol.REPEAT_ONE else Symbol.REPEAT, size = 22.dp)
    }
}

@Composable
private fun Panel(title: String, modifier: Modifier, content: @Composable () -> Unit) =
    Column(modifier.fillMaxWidth().bevel(raised = false, face = Retro.face, edge = 1.dp).padding(horizontal = 8.dp, vertical = 6.dp), Arrangement.spacedBy(6.dp)) {
        TitleBar(title)
        content()
    }

private fun fraction(value: Int, min: Int, max: Int) = (value - min).toFloat() / (max - min)

private fun valueAt(fraction: Float, min: Int, max: Int) = min + Math.round(fraction * (max - min))
