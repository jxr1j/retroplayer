package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import io.github.jxr1j.retroplayer.playback.SpectrumAnalyzer
import io.github.jxr1j.retroplayer.playback.SpectrumTap
import java.util.Locale

/** Die beiden Felder oben: links Zeit, Format und Spektrum, rechts Titel und technische Angaben. */
@Composable
fun PlayerDisplay(ui: PlayerUi, positionMs: Long, message: String?, spectrum: SpectrumTap, modifier: Modifier = Modifier) {
    val look = Skin.look
    val display = look.display
    Row(modifier.height(display.height), Arrangement.spacedBy(10.dp)) {
        Panel(Place.TIME, Modifier.weight(0.386f).fillMaxHeight(), look.well, look.wellRim, display.frame) {
            Column(
                Modifier.fillMaxSize().padding(start = 11.dp, end = 11.dp, top = 8.dp, bottom = 10.dp),
                horizontalAlignment = if (display.centered) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                Row(if (display.centered) Modifier else Modifier.fillMaxWidth()) {
                    Time(ui, positionMs)
                    if (!display.centered) {
                        Spacer(Modifier.weight(1f))
                        CodecBadge(ui, Modifier.padding(top = 4.dp))
                    }
                }
                Spectrum(spectrum, ui, positionMs, Modifier.padding(top = 7.dp, end = display.spectrumEnd).fillMaxWidth().weight(1f))
            }
        }
        Panel(Place.TITLE, Modifier.weight(0.614f).fillMaxHeight(), display.titleWell ?: look.well, display.titleRim ?: look.wellRim, display.frame, idle = ui.technicalData.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(start = display.titleStart, end = display.titleEnd, top = 10.dp, bottom = 9.dp)) {
                if (display.titleCentered && message == null) Spacer(Modifier.weight(0.7f))
                Headlines(ui, message)
                Spacer(Modifier.weight(1f))
                TechnicalData(ui)
            }
        }
    }
}

/** Dieselben Angaben anders angeordnet: die Zeit als Reiter über dem Titel, der Regler für die Position mit im Feld. */
@Composable
fun StackedDisplay(ui: PlayerUi, positionMs: Long, message: String?, spectrum: SpectrumTap, modifier: Modifier = Modifier, slider: @Composable (Modifier) -> Unit) {
    val look = Skin.look
    val display = look.display
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Panel(Place.TIME, Modifier.offset(y = look.rim).width(74.dp).height(42.dp), look.well, look.wellRim) {
            Box(Modifier.fillMaxSize(), Alignment.TopCenter) { Time(ui, positionMs) }
        }
        Panel(Place.TITLE, Modifier.fillMaxWidth().height(131.dp), look.well, look.wellRim) {
            Column(Modifier.fillMaxSize().padding(top = 21.dp)) {
                Column(Modifier.fillMaxWidth().height(75.dp).padding(start = display.titleStart, end = display.titleEnd)) {
                    Headlines(ui, message)
                    TechnicalData(ui)
                    Spectrum(spectrum, ui, positionMs, Modifier.padding(top = 3.dp, bottom = 8.dp).fillMaxWidth().weight(1f))
                }
                Row(Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    SymbolIcon(Symbol.NOTE, size = 13.dp)
                    slider(Modifier.weight(1f).fillMaxHeight())
                    SymbolIcon(Symbol.DIAL, size = 13.dp)
                }
            }
        }
    }
}

@Composable
private fun CodecBadge(ui: PlayerUi, modifier: Modifier = Modifier) {
    val codec = ui.codec ?: return
    Box(modifier.background(Skin.signal, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 1.dp)) {
        Txt(codec, color = Skin.look.signalText, size = 9.sp, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun TechnicalData(ui: PlayerUi) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    val display = Skin.look.display
    if (display.centered) CodecBadge(ui)
    if (display.detailLines == 1) Txt(ui.technicalData.joinToString(SEPARATOR), Modifier.weight(1f), display.detail, 9.5.sp, fit = true)
    else Column(Modifier.weight(1f)) {
        val (first, rest) = ui.technicalData.let { it.take(1) to it.drop(1) }
        for (line in listOf(first, rest)) if (line.isNotEmpty()) Txt(line.joinToString(SEPARATOR), color = display.detail, size = 8.5.sp)
    }
}

@Composable
private fun Headlines(ui: PlayerUi, message: String?) {
    val display = Skin.look.display
    if (message != null) {
        Txt(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Skin.signal, 14.sp, FontWeight.SemiBold, maxLines = 3)
    } else {
        val lines = ui.headline(display.dash)
        lines.forEachIndexed { place, line -> Headline(line, if (place == lines.lastIndex) display.title else display.artist) }
    }
}

/** Eine Zeile des Titels. Ist sie zu lang, läuft sie durch. */
@Composable
private fun Headline(text: String, color: Color) = Txt(
    text,
    Modifier.fillMaxWidth().bleed(Skin.look.display.titleGlow != null).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_500, repeatDelayMillis = 1_500, spacing = MarqueeSpacing(40.dp), velocity = 36.dp).padding(if (Skin.look.display.titleGlow != null) BLEED else 0.dp),
    color, Skin.look.display.titleSize.sp, FontWeight.SemiBold, align = if (Skin.look.display.titleCentered) TextAlign.Center else TextAlign.Start, glow = Skin.look.display.titleGlow,
)

/** Lässt den Inhalt um [BLEED] über den Rand ragen, damit die Laufschrift den Schein der Buchstaben nicht abschneidet. */
private fun Modifier.bleed(on: Boolean) = if (!on) this else layout { measurable, constraints ->
    val edge = BLEED.roundToPx()
    val inner = measurable.measure(constraints.offset(2 * edge, 2 * edge))
    layout(inner.width - 2 * edge, inner.height - 2 * edge) { inner.place(-edge, -edge) }
}

private val BLEED = 6.dp

/** Minuten und Sekunden mit ihren Beschriftungen. Antippen wechselt zur verbleibenden Zeit. */
@Composable
private fun Time(ui: PlayerUi, positionMs: Long) {
    var showRemaining by rememberSaveable { mutableStateOf(false) }
    val remaining = showRemaining && ui.durationMs > 0
    val shown = if (remaining) (ui.durationMs - positionMs).coerceAtLeast(0) else positionMs.coerceAtLeast(0)
    val seconds = shown / 1000
    val display = Skin.look.display
    // Mit Minuszeichen oder ab 100 Minuten braucht es mehr Platz.
    val long = remaining || seconds >= 6_000
    val digits = if (long) (display.timeSize * 0.766f).sp else display.timeSize.sp
    Row(
        Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Zwischen gespielter und verbleibender Zeit wechseln") { showRemaining = !showRemaining }
            .clearAndSetSemantics { contentDescription = (if (remaining) "Verbleibend " else "Gespielt ") + formatTime(shown) },
    ) {
        for ((number, unit) in listOf((if (remaining) "−" else "") + twoDigits(seconds / 60) to "MIN", twoDigits(seconds % 60) to "SEC")) {
            if (unit == "SEC") {
                Box(Modifier.height(TIME_HEIGHT), Alignment.Center) {
                    if (display.segments) SegmentDigits(":", long) else Txt(":", Modifier.offset(y = (-1).dp), display.time, digits, FontWeight.SemiBold, glow = display.timeGlow)
                }
            }
            Column(horizontalAlignment = if (display.unitCentered) Alignment.CenterHorizontally else Alignment.Start) {
                Box(Modifier.height(TIME_HEIGHT), Alignment.Center) {
                    if (display.segments) SegmentDigits(number, long) else Txt(number, if (Skin.look.isOriginal) Modifier else Modifier.wrapContentHeight(unbounded = true), display.time, digits, FontWeight.SemiBold, glow = display.timeGlow)
                }
                Txt(unit, color = display.unit, size = 8.sp)
            }
        }
    }
}

private val TIME_HEIGHT = 27.dp

/** Welche der sieben Balken eine Ziffer braucht: oben, oben rechts, unten rechts, unten, unten links, oben links, Mitte. */
private val SEGMENTS = listOf("1111110", "0110000", "1101101", "1111001", "0110011", "1011011", "1011111", "1110000", "1111111", "1111011")

/** Ziffern wie bei einem Radiowecker. */
@Composable
private fun SegmentDigits(text: String, small: Boolean) {
    val display = Skin.look.display
    val high = if (small) 18.dp else 24.dp
    Row(Modifier.padding(horizontal = 1.5.dp), Arrangement.spacedBy(3.dp)) {
        for (sign in text) {
            Canvas(Modifier.size(if (sign == ':') high * 0.2f else high * 0.55f, high)) {
                val bar = size.height * 0.13f
                if (sign == ':') {
                    for (y in listOf(0.32f, 0.7f)) drawCircle(display.time, bar * 0.75f, Offset(size.width / 2, size.height * y))
                    return@Canvas
                }
                val middle = size.height / 2
                val gap = bar * 0.12f
                fun flat(y: Float) = Path().apply {
                    moveTo(bar / 2 + gap, y); lineTo(bar + gap, y - bar / 2); lineTo(size.width - bar - gap, y - bar / 2)
                    lineTo(size.width - bar / 2 - gap, y); lineTo(size.width - bar - gap, y + bar / 2); lineTo(bar + gap, y + bar / 2); close()
                }
                fun upright(x: Float, top: Float, bottom: Float) = Path().apply {
                    moveTo(x, top + gap); lineTo(x + bar / 2, top + bar / 2 + gap); lineTo(x + bar / 2, bottom - bar / 2 - gap)
                    lineTo(x, bottom - gap); lineTo(x - bar / 2, bottom - bar / 2 - gap); lineTo(x - bar / 2, top + bar / 2 + gap); close()
                }
                val (left, right) = bar / 2 to size.width - bar / 2
                val (top, bottom) = bar / 2 to size.height - bar / 2
                val paths = listOf(flat(top), upright(right, top, middle), upright(right, middle, bottom), flat(bottom), upright(left, middle, bottom), upright(left, top, middle), flat(middle))
                val lit = if (sign.isDigit()) SEGMENTS[sign.digitToInt()] else "0000001"
                paths.forEachIndexed { index, path ->
                    if (lit[index] == '1') {
                        display.timeGlow?.let { drawGlow(it, path, 1.5.dp) }
                        drawPath(path, display.time)
                    } else drawPath(path, display.time.copy(alpha = 0.1f))
                }
            }
        }
    }
}

private fun twoDigits(number: Long) = number.toString().padStart(2, '0')

@Composable
private fun Spectrum(tap: SpectrumTap, ui: PlayerUi, positionMs: Long, modifier: Modifier) {
    val isPlaying = ui.isPlaying
    val state = if (isPlaying) "Läuft" else if (positionMs > 0) "Pausiert" else "Gestoppt"
    val display = Skin.look.display
    val analyzer = remember(tap) { SpectrumAnalyzer(tap) }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(analyzer, isPlaying) {
        var last = withFrameNanos { it }
        do {
            val moving = withFrameNanos { now ->
                analyzer.update((now - last) / 1e9f, isPlaying).also { last = now }
            }
            frame++
        } while (moving)
    }
    Canvas(modifier.semantics { contentDescription = state }) {
        frame // Lesen genügt, damit bei jedem Bild neu gezeichnet wird.
        val pitch = size.width / (analyzer.bars - 0.38f)
        val bar = Size(pitch * 0.62f, size.height)
        if (display.baseline != null) drawRect(display.baseline, Offset(0f, size.height), Size(size.width, 1.dp.toPx()))
        for (index in 0 until analyzer.bars) {
            val x = index * pitch
            if (display.slots != null) drawRect(display.slots, Offset(x, 0f), bar)
            val height = size.height * analyzer.levels[index]
            if (height < 1f) continue
            val color = if (index < analyzer.bars - HIGH_BARS) display.bars else display.highBars
            drawRect(Brush.verticalGradient(color, size.height - height, size.height), Offset(x, size.height - height), Size(bar.width, height))
        }
    }
}

private const val HIGH_BARS = 5

private const val SEPARATOR = "  •  "

/** «24-BIT / 96KHZ», «2412 KBPS» und «STEREO», so weit bekannt. */
private val PlayerUi.technicalData: List<String>
    get() {
        val rate = kilohertz(sampleRate).let { if (it.isEmpty()) it else it + "KHZ" }
        return listOf(
            listOf(if (bits > 0) "$bits-BIT" else "", rate).filter { it.isNotEmpty() }.joinToString(" / "),
            if (bitrate > 0) "${(bitrate + 500) / 1000} KBPS" else "",
            when (channels) { 0 -> ""; 1 -> "MONO"; 2 -> "STEREO"; else -> "$channels KANAL" },
        ).filter { it.isNotEmpty() }
    }

private fun kilohertz(sampleRate: Int): String = when {
    sampleRate <= 0 -> ""
    sampleRate % 1000 == 0 -> "${sampleRate / 1000}"
    else -> String.format(Locale.ROOT, "%.1f", sampleRate / 1000.0)
}

/** «01. INTERPRET» und darunter «TITEL», beim Original mit Gedankenstrich dazwischen. */
private fun PlayerUi.headline(dash: Boolean): List<String> = when {
    title == null -> listOf("KEIN TITEL")
    artist.isNullOrEmpty() -> listOf("${twoDigits(number.toLong())}. ${title.uppercase()}")
    else -> listOf("${twoDigits(number.toLong())}. ${artist.uppercase()}${if (dash) " —" else ""}", title.uppercase())
}

/** «Interpret — Titel», wie es in den Listen steht. */
fun lineOf(title: String, artist: String?): String = if (artist.isNullOrEmpty()) title else "$artist — $title"

/** `3:07`, ab einer Stunde `1:02:03`. */
fun formatTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    val tail = (seconds % 60).toString().padStart(2, '0')
    return if (seconds < 3600) "${seconds / 60}:$tail" else "${seconds / 3600}:${(seconds / 60 % 60).toString().padStart(2, '0')}:$tail"
}

/** `3:07.4`, für die Punkte der A-B-Schleife. */
fun formatTimeExact(ms: Long): String = formatTime(ms) + "." + ms.coerceAtLeast(0) / 100 % 10
