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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jxr1j.retroplayer.playback.SpectrumAnalyzer
import io.github.jxr1j.retroplayer.playback.SpectrumTap
import java.util.Locale

/** Die beiden dunklen Felder oben: links Zeit, Format und Spektrum, rechts Titel und technische Angaben. */
@Composable
fun PlayerDisplay(ui: PlayerUi, positionMs: Long, message: String?, spectrum: SpectrumTap, modifier: Modifier = Modifier) =
    Row(modifier.height(100.dp), Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(0.386f).fillMaxHeight().well().padding(start = 11.dp, end = 11.dp, top = 8.dp, bottom = 10.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Time(ui, positionMs)
                Spacer(Modifier.weight(1f))
                ui.codec?.let { codec ->
                    Box(Modifier.padding(top = 4.dp).background(Skin.orange, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 1.dp)) {
                        Txt(codec, color = Skin.well, size = 9.sp, weight = FontWeight.SemiBold)
                    }
                }
            }
            val state = if (ui.isPlaying) "Läuft" else if (positionMs > 0) "Pausiert" else "Gestoppt"
            Spectrum(spectrum, ui.isPlaying, Modifier.padding(top = 7.dp).fillMaxWidth().weight(1f).semantics { contentDescription = state })
        }
        Column(Modifier.weight(0.614f).fillMaxHeight().well().padding(start = 11.dp, end = 11.dp, top = 10.dp, bottom = 9.dp)) {
            if (message != null) {
                Txt(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Skin.orange, 14.sp, FontWeight.SemiBold, maxLines = 3)
            } else {
                for (line in ui.headline) Headline(line)
            }
            Spacer(Modifier.weight(1f))
            Txt(ui.technicalData, Modifier.fillMaxWidth(), Skin.textDim, 9.5.sp, fit = true)
        }
    }

/** Eine Zeile des Titels. Ist sie zu lang, läuft sie durch. */
@Composable
private fun Headline(text: String) = Txt(
    text,
    Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_500, repeatDelayMillis = 1_500, spacing = MarqueeSpacing(40.dp), velocity = 36.dp),
    Skin.lime, 15.sp, FontWeight.SemiBold,
)

/** Minuten und Sekunden mit ihren Beschriftungen. Antippen wechselt zur verbleibenden Zeit. */
@Composable
private fun Time(ui: PlayerUi, positionMs: Long) {
    var showRemaining by rememberSaveable { mutableStateOf(false) }
    val remaining = showRemaining && ui.durationMs > 0
    val shown = if (remaining) (ui.durationMs - positionMs).coerceAtLeast(0) else positionMs.coerceAtLeast(0)
    val seconds = shown / 1000
    val digits = if (remaining || seconds >= 6_000) 18.sp else 23.5.sp
    Row(
        Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Zwischen gespielter und verbleibender Zeit wechseln") { showRemaining = !showRemaining }
            .clearAndSetSemantics { contentDescription = (if (remaining) "Verbleibend " else "Gespielt ") + formatTime(shown) },
    ) {
        for ((number, unit) in listOf((if (remaining) "−" else "") + twoDigits(seconds / 60) to "MIN", twoDigits(seconds % 60) to "SEC")) {
            if (unit == "SEC") Box(Modifier.height(TIME_HEIGHT), Alignment.Center) { Txt(":", Modifier.offset(y = (-1).dp), Skin.lime, digits, FontWeight.SemiBold) }
            Column {
                Box(Modifier.height(TIME_HEIGHT), Alignment.Center) { Txt(number, color = Skin.lime, size = digits, weight = FontWeight.SemiBold) }
                Txt(unit, color = Skin.textDim, size = 8.sp)
            }
        }
    }
}

private val TIME_HEIGHT = 27.dp

private fun twoDigits(number: Long) = number.toString().padStart(2, '0')

@Composable
private fun Spectrum(tap: SpectrumTap, isPlaying: Boolean, modifier: Modifier) {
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
    Canvas(modifier) {
        frame // Lesen genügt, damit bei jedem Bild neu gezeichnet wird.
        val pitch = size.width / (analyzer.bars - 0.38f)
        val bar = Size(pitch * 0.62f, size.height)
        for (index in 0 until analyzer.bars) {
            val x = index * pitch
            drawRect(Skin.wellLit, Offset(x, 0f), bar)
            val height = size.height * analyzer.levels[index]
            if (height < 1f) continue
            val color = if (index < analyzer.bars - ORANGE_BARS) LIME_BAR else ORANGE_BAR
            drawRect(Brush.verticalGradient(color, size.height - height, size.height), Offset(x, size.height - height), Size(bar.width, height))
        }
    }
}

private const val ORANGE_BARS = 5
private val LIME_BAR = listOf(Skin.lime, Skin.limeDeep)
private val ORANGE_BAR = listOf(Skin.orange, Skin.orange)

/** «24-BIT / 96KHZ • 2412 KBPS • STEREO», so weit bekannt. */
private val PlayerUi.technicalData: String
    get() {
        val rate = kilohertz(sampleRate).let { if (it.isEmpty()) it else it + "KHZ" }
        return listOf(
            listOf(if (bits > 0) "$bits-BIT" else "", rate).filter { it.isNotEmpty() }.joinToString(" / "),
            if (bitrate > 0) "${(bitrate + 500) / 1000} KBPS" else "",
            when (channels) { 0 -> ""; 1 -> "MONO"; 2 -> "STEREO"; else -> "$channels KANAL" },
        ).filter { it.isNotEmpty() }.joinToString("  •  ")
    }

private fun kilohertz(sampleRate: Int): String = when {
    sampleRate <= 0 -> ""
    sampleRate % 1000 == 0 -> "${sampleRate / 1000}"
    else -> String.format(Locale.ROOT, "%.1f", sampleRate / 1000.0)
}

/** «01. INTERPRET —» und darunter «TITEL». */
private val PlayerUi.headline: List<String>
    get() = when {
        title == null -> listOf("KEIN TITEL")
        artist.isNullOrEmpty() -> listOf("${twoDigits(number.toLong())}. ${title.uppercase()}")
        else -> listOf("${twoDigits(number.toLong())}. ${artist.uppercase()} —", title.uppercase())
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
