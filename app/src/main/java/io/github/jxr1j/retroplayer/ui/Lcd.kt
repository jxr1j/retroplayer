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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jxr1j.retroplayer.playback.Settings
import io.github.jxr1j.retroplayer.playback.SpectrumAnalyzer
import io.github.jxr1j.retroplayer.playback.SpectrumTap
import java.util.Locale

/** Die grüne Anzeige: Laufschrift, Zeit, Spektrum und technische Angaben. */
@Composable
fun LcdDisplay(ui: PlayerUi, positionMs: Long, message: String?, settings: Settings, spectrum: SpectrumTap, modifier: Modifier = Modifier) {
    var showRemaining by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier
            .bevel(raised = false, face = Retro.lcd, edge = 3.dp)
            .drawWithContent {
                drawContent()
                // Feine Zeilen wie auf einem echten Display.
                val step = 3.dp.toPx()
                var y = 3.dp.toPx()
                while (y < size.height - 3.dp.toPx()) {
                    drawRect(Color.Black.copy(alpha = 0.16f), Offset(3.dp.toPx(), y), Size(size.width - 6.dp.toPx(), 1.dp.toPx()))
                    y += step
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ScreenText(
            message ?: ui.headline,
            Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_500, repeatDelayMillis = 1_500, spacing = MarqueeSpacing(48.dp), velocity = 45.dp),
            color = if (message != null) Retro.ledOn else Retro.lcdGlow, size = 25.sp, fixed = true,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            val remaining = showRemaining && ui.durationMs > 0
            val shown = if (remaining) (ui.durationMs - positionMs).coerceAtLeast(0) else positionMs
            SegmentTime(
                shown, negative = remaining, visible = ui.count > 0,
                Modifier.height(44.dp).width(132.dp)
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Zwischen gespielter und verbleibender Zeit wechseln") { showRemaining = !showRemaining }
                    .semantics { contentDescription = (if (remaining) "Verbleibend " else "Gespielt ") + formatTime(shown) },
            )
            Box(Modifier.weight(1f).padding(start = 12.dp)) { Spectrum(spectrum, ui.isPlaying, Modifier.fillMaxWidth().height(48.dp)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LcdNote(ui.formatInfo)
            LcdNote(statusOf(ui, settings))
        }
    }
}

@Composable
private fun LcdNote(text: String) = Label(text, color = Retro.lcdDim, size = 10.sp)

private fun statusOf(ui: PlayerUi, settings: Settings): String = buildList {
    if (settings.speed != Settings.NORMAL_SPEED) add(Settings.formatSpeed(settings.speed) + "×")
    if (settings.audibleLoop(ui.uri) != null) add("A-B")
    if (ui.count > 0) add("${ui.number}/${ui.count}")
}.joinToString("  ")

/** «320 KBPS  44.1 KHZ  STEREO», soweit bekannt. */
val PlayerUi.formatInfo: String
    get() = buildList {
        if (bitrate > 0) add("${(bitrate + 500) / 1000} KBPS")
        if (sampleRate > 0) add((if (sampleRate % 1000 == 0) "${sampleRate / 1000}" else String.format(Locale.ROOT, "%.1f", sampleRate / 1000.0)) + " KHZ")
        when (channels) {
            0 -> Unit
            1 -> add("MONO")
            2 -> add("STEREO")
            else -> add("$channels KANAL")
        }
    }.joinToString("  ")

val PlayerUi.headline: String
    get() = when {
        title == null -> "Blechklang · Ordner wählen und antippen"
        artist.isNullOrEmpty() -> title
        else -> "$artist – $title"
    }

/** Zeit in Siebensegment-Ziffern. Nicht leuchtende Segmente schimmern schwach durch. */
@Composable
private fun SegmentTime(ms: Long, negative: Boolean, visible: Boolean, modifier: Modifier) {
    val seconds = ms / 1000
    // Ab hundert Minuten Stunden und Minuten, sonst Minuten und Sekunden.
    val (left, right) = if (seconds < 6000) seconds / 60 to seconds % 60 else seconds / 3600 to seconds / 60 % 60
    val digits = if (visible) (left.toString().padStart(2, '0') + right.toString().padStart(2, '0')) else "    "
    Canvas(modifier) {
        val digitWidth = size.height * 0.54f
        val gap = size.height * 0.13f
        val colon = size.height * 0.2f
        var x = size.height * 0.2f
        drawRect(if (negative) Retro.lcdGlow else Retro.lcdGhost, Offset(0f, size.height / 2 - 1.5.dp.toPx()), Size(x * 0.7f, 3.dp.toPx()))
        digits.forEachIndexed { index, digit ->
            if (index == 2) {
                val dot = Size(4.dp.toPx(), 4.dp.toPx())
                val color = if (visible) Retro.lcdGlow else Retro.lcdGhost
                drawRect(color, Offset(x + colon / 2 - dot.width, size.height * 0.28f), dot)
                drawRect(color, Offset(x + colon / 2 - dot.width, size.height * 0.64f), dot)
                x += colon
            }
            drawDigit(digit, Offset(x, 0f), Size(digitWidth, size.height))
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
        val gap = 2.dp.toPx()
        val barWidth = (size.width + gap) / analyzer.bars - gap
        val blocks = 12
        val blockHeight = (size.height + 1.dp.toPx()) / blocks - 1.dp.toPx()
        for (bar in 0 until analyzer.bars) {
            val x = bar * (barWidth + gap)
            val lit = Math.round(analyzer.levels[bar] * blocks)
            val peak = Math.round(analyzer.peaks[bar] * blocks)
            for (block in 0 until blocks) {
                val color = when {
                    block < lit -> if (block >= blocks - 2) Retro.ledOn else if (block >= blocks * 0.6) Retro.lcdGlow else Retro.lcdDim
                    peak > 0 && block == peak - 1 -> Retro.lcdGlow
                    else -> Retro.lcdGhost
                }
                drawRect(color, Offset(x, size.height - (block + 1) * blockHeight - block * 1.dp.toPx()), Size(barWidth, blockHeight))
            }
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
