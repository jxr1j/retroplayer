package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jxr1j.retroplayer.playback.Settings
import io.github.jxr1j.retroplayer.playback.SpectrumAnalyzer
import io.github.jxr1j.retroplayer.playback.SpectrumTap
import java.util.Locale

/** Die Anzeige: links Zeit und Spektrum, rechts Laufschrift, technische Angaben und Lautstärke. */
@Composable
fun PlayerDisplay(
    ui: PlayerUi, positionMs: Long, message: String?, settings: Settings, spectrum: SpectrumTap, onVolume: (Int) -> Unit, modifier: Modifier = Modifier,
) = Row(modifier.height(96.dp), Arrangement.spacedBy(6.dp)) {
    var showRemaining by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.weight(0.4f).fillMaxHeight().bevel(raised = false, face = Retro.lcd).drawBehind { drawDots() }.padding(horizontal = 8.dp, vertical = 7.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            StateLamp(ui, positionMs)
            val remaining = showRemaining && ui.durationMs > 0
            val shown = if (remaining) (ui.durationMs - positionMs).coerceAtLeast(0) else positionMs
            SegmentTime(
                shown, negative = remaining, visible = ui.count > 0,
                Modifier.weight(1f).fillMaxHeight()
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Zwischen gespielter und verbleibender Zeit wechseln") { showRemaining = !showRemaining }
                    .semantics { contentDescription = (if (remaining) "Verbleibend " else "Gespielt ") + formatTime(shown) },
            )
        }
        Spectrum(spectrum, ui.isPlaying, Modifier.fillMaxWidth().weight(1f))
    }
    Column(Modifier.weight(0.6f).fillMaxHeight(), Arrangement.SpaceBetween) {
        Box(Modifier.fillMaxWidth().height(32.dp).bevel(raised = false, face = Retro.lcd).padding(horizontal = 7.dp), Alignment.CenterStart) {
            ScreenText(
                message ?: ui.headline,
                Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_500, repeatDelayMillis = 1_500, spacing = MarqueeSpacing(48.dp), velocity = 45.dp),
                color = if (message != null) Retro.amber else Retro.lcdGlow, size = 22.sp, fixed = true,
            )
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            NumberWindow(if (ui.bitrate > 0) "${(ui.bitrate + 500) / 1000}" else "", 36.dp)
            UnitText("kbps")
            NumberWindow(kilohertz(ui.sampleRate), 38.dp)
            UnitText("kHz")
            Spacer(Modifier.weight(1f))
            if (ui.channels > 2) {
                UnitText("${ui.channels} Kanal", lit = true)
            } else {
                UnitText("mono", lit = ui.channels == 1)
                UnitText("stereo", lit = ui.channels == 2)
            }
        }
        Row(Modifier.fillMaxWidth().height(30.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            VolumeSlider(ui, onVolume, Modifier.weight(1f).fillMaxHeight())
            Label(statusOf(ui, settings), color = Retro.lcdGlow, size = 9.sp)
        }
    }
}

/** Lautstärke des Handys, wie mit den Tasten am Rand. */
@Composable
private fun VolumeSlider(ui: PlayerUi, onVolume: (Int) -> Unit, modifier: Modifier) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val level = if (ui.maxVolume > 0) ui.volume.toFloat() / ui.maxVolume else 0f
    val set = { to: Float -> Math.round(to * ui.maxVolume).let { if (it != ui.volume) onVolume(it) } }
    MetalSlider(
        value = dragged ?: level,
        onChange = { dragged = it; set(it) },
        description = "Lautstärke", valueText = "${Math.round(level * 100)} Prozent",
        modifier = modifier, enabled = ui.maxVolume > 0, tint = Retro.heat(dragged ?: level),
        onFinished = { dragged = null }, onTap = set,
    )
}

@Composable
private fun NumberWindow(number: String, width: Dp) = Box(Modifier.width(width).height(22.dp).bevel(raised = false, face = Retro.lcd, edge = 1.dp), Alignment.Center) {
    ScreenText(number, color = Retro.lcdGlow, size = 18.sp, fixed = true)
}

/** Einheit neben einem Zahlenfeld. [lit] macht daraus eine Leuchtschrift, die an oder aus ist. */
@Composable
private fun UnitText(text: String, lit: Boolean? = null) = ScreenText(
    text, color = when (lit) { null -> Retro.label; true -> Retro.lcdGlow; false -> Retro.light }, size = 16.sp, fixed = true,
)

private fun kilohertz(sampleRate: Int): String = when {
    sampleRate <= 0 -> ""
    sampleRate % 1000 == 0 -> "${sampleRate / 1000}"
    else -> String.format(Locale.ROOT, "%.1f", sampleRate / 1000.0)
}

/** Läuft, pausiert oder gestoppt, mit zwei Lämpchen daneben. */
@Composable
private fun StateLamp(ui: PlayerUi, positionMs: Long) {
    val state = if (ui.isPlaying) "Läuft" else if (positionMs > 0) "Pausiert" else "Gestoppt"
    Row(Modifier.semantics { contentDescription = state }, Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
        Canvas(Modifier.width(3.dp).height(12.dp)) {
            val dot = Size(size.width, size.width)
            drawRect(if (ui.isPlaying) Retro.lcdGlow else Retro.lcdGhost, size = dot)
            drawRect(if (ui.isPlaying) Color(0xFF3A0D08) else Color(0xFFE0341C), Offset(0f, size.height - dot.height), dot)
        }
        SymbolIcon(if (ui.isPlaying) Symbol.PLAY else if (positionMs > 0) Symbol.PAUSE else Symbol.STOP, size = 14.dp, color = Retro.lcdGlow)
    }
}

/** Feines Punktraster hinter Zeit und Spektrum. */
private fun DrawScope.drawDots() {
    val step = 4.dp.toPx()
    val dot = Size(1.dp.toPx(), 1.dp.toPx())
    var y = step
    while (y < size.height - step / 2) {
        var x = step
        while (x < size.width - step / 2) {
            drawRect(Color(0xFF16221A), Offset(x, y), dot)
            x += step
        }
        y += step
    }
}

private fun statusOf(ui: PlayerUi, settings: Settings): String = buildList {
    if (settings.speed != Settings.NORMAL_SPEED) add(Settings.formatSpeed(settings.speed) + "×")
    if (settings.audibleLoop(ui.uri) != null) add("A-B")
    if (ui.count > 0) add("${ui.number}/${ui.count}")
}.joinToString("  ")

/** «4. Interpret - Titel (3:50)» */
private val PlayerUi.headline: String
    get() = when (title) {
        null -> "Yuamp · Ordner wählen und antippen"
        else -> "$number. ${lineOf(title, artist)}" + if (durationMs > 0) " (${formatTime(durationMs)})" else ""
    }

/** «Interpret - Titel», wie es in Listen und auf der Anzeige steht. */
fun lineOf(title: String, artist: String?): String = if (artist.isNullOrEmpty()) title else "$artist - $title"

/** Zeit in Siebensegment-Ziffern. Nicht leuchtende Segmente schimmern schwach durch. */
@Composable
private fun SegmentTime(ms: Long, negative: Boolean, visible: Boolean, modifier: Modifier) {
    val seconds = ms / 1000
    // Ab hundert Minuten Stunden und Minuten, sonst Minuten und Sekunden.
    val (left, right) = if (seconds < 6000) seconds / 60 to seconds % 60 else seconds / 3600 to seconds / 60 % 60
    val digits = if (visible) (left.toString().padStart(2, '0') + right.toString().padStart(2, '0')) else "    "
    Canvas(modifier) {
        val height = minOf(size.height, size.width / 3.3f)
        val top = (size.height - height) / 2
        val digitWidth = height * 0.54f
        val gap = height * 0.15f
        val colon = height * 0.22f
        // Rechtsbündig, links bleibt Platz für das Minus.
        var x = size.width - 4 * digitWidth - 3 * gap - colon
        if (negative) drawRect(Retro.lcdGlow, Offset(x - gap - height * 0.2f, top + height / 2 - 1.dp.toPx()), Size(height * 0.2f, 2.dp.toPx()))
        digits.forEachIndexed { index, digit ->
            if (index == 2) {
                val dot = Size(3.dp.toPx(), 3.dp.toPx())
                val color = if (visible) Retro.lcdGlow else Retro.lcdGhost
                drawRect(color, Offset(x + (colon - gap - dot.width) / 2, top + height * 0.27f), dot)
                drawRect(color, Offset(x + (colon - gap - dot.width) / 2, top + height * 0.65f), dot)
                x += colon
            }
            drawDigit(digit, Offset(x, top), Size(digitWidth, height))
            x += digitWidth + gap
        }
    }
}

/** Segmente in der Reihenfolge oben, rechts oben, rechts unten, unten, links unten, links oben, Mitte. */
private val SEGMENTS = mapOf(
    '0' to "1111110", '1' to "0110000", '2' to "1101101", '3' to "1111001", '4' to "0110011",
    '5' to "1011011", '6' to "1011111", '7' to "1110000", '8' to "1111111", '9' to "1111011",
)

private fun DrawScope.drawDigit(digit: Char, at: Offset, area: Size) {
    val lit = SEGMENTS[digit] ?: "0000000"
    val t = area.height * 0.11f
    val half = area.height / 2
    fun horizontal(y: Float) = Path().apply {
        moveTo(at.x + t * 0.6f, y); lineTo(at.x + t * 1.1f, y - t / 2); lineTo(at.x + area.width - t * 1.1f, y - t / 2)
        lineTo(at.x + area.width - t * 0.6f, y); lineTo(at.x + area.width - t * 1.1f, y + t / 2); lineTo(at.x + t * 1.1f, y + t / 2); close()
    }
    fun vertical(x: Float, top: Float) = Path().apply {
        val bottom = top + half - t
        moveTo(x, top); lineTo(x + t / 2, top + t / 2); lineTo(x + t / 2, bottom - t / 2)
        lineTo(x, bottom); lineTo(x - t / 2, bottom - t / 2); lineTo(x - t / 2, top + t / 2); close()
    }
    val left = at.x + t / 2
    val right = at.x + area.width - t / 2
    val paths = listOf(
        horizontal(at.y + t / 2), vertical(right, at.y + t * 0.6f), vertical(right, at.y + half + t * 0.4f),
        horizontal(at.y + area.height - t / 2), vertical(left, at.y + half + t * 0.4f), vertical(left, at.y + t * 0.6f), horizontal(at.y + half),
    )
    paths.forEachIndexed { index, path -> if (lit[index] == '0') drawPath(path, Retro.lcdGhost) }
    paths.forEachIndexed { index, path -> if (lit[index] == '1') drawPath(path, Retro.lcdGlow) }
}

/** Balken aus einzelnen Blöcken mit einem langsam fallenden Strich darüber. */
@Composable
private fun Spectrum(tap: SpectrumTap, isPlaying: Boolean, modifier: Modifier) {
    val analyzer = remember(tap) { SpectrumAnalyzer(tap) }
    var frame by remember { mutableIntStateOf(0) }
    var last by remember { mutableLongStateOf(0L) }
    LaunchedEffect(analyzer, isPlaying) {
        // Läuft nur, solange sich etwas bewegt, und steht still, wenn die App nicht sichtbar ist.
        last = withFrameNanos { it }
        do {
            val now = withFrameNanos { it }
            val moving = analyzer.update(((now - last) / 1e9f).coerceIn(0f, 0.1f), isPlaying)
            last = now
            frame++
        } while (moving)
    }
    Canvas(modifier.clearAndSetSemantics { }) {
        frame // Lesen genügt, damit bei jedem Bild neu gezeichnet wird.
        val gap = 1.dp.toPx()
        val barWidth = (size.width + gap) / analyzer.bars - gap
        val blocks = 14
        val blockHeight = size.height / blocks
        for (bar in 0 until analyzer.bars) {
            val x = bar * (barWidth + gap)
            val lit = Math.round(analyzer.levels[bar] * blocks)
            val peak = Math.round(analyzer.peaks[bar] * blocks)
            for (block in 0 until lit) {
                drawRect(Retro.heat(block / (blocks - 1f)), Offset(x, size.height - (block + 1) * blockHeight), Size(barWidth, blockHeight * 0.8f))
            }
            if (peak > 0) drawRect(Color(0xFFB9C2C9), Offset(x, size.height - peak * blockHeight), Size(barWidth, 1.dp.toPx()))
            drawRect(Color(0xFF2C5FA8), Offset(x, size.height + 1.dp.toPx()), Size(1.5.dp.toPx(), 1.5.dp.toPx()))
        }
    }
}

/** `3:07`, ab einer Stunde `1:02:03`. */
fun formatTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    val tail = (seconds % 60).toString().padStart(2, '0')
    return if (seconds < 3600) "${seconds / 60}:$tail" else "${seconds / 3600}:${(seconds / 60 % 60).toString().padStart(2, '0')}:$tail"
}

/** `3:07.4`, für die Punkte der A-B-Schleife. */
fun formatTimeExact(ms: Long): String = formatTime(ms) + "." + ms.coerceAtLeast(0) / 100 % 10
