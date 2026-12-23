package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jxr1j.retroplayer.playback.Design

/** Das gewählte Design. Wer hier liest, zeichnet sich nach einem Wechsel von selbst neu. */
object Skin {
    var look by mutableStateOf(lookOf(Design.ORIGINAL))

    val text get() = look.text
    val textSoft get() = look.textSoft
    val textDim get() = look.textDim
    val symbol get() = look.symbol
    val line get() = look.line
    val accent get() = look.accent
    val signal get() = look.signal

    fun face(role: Role, down: Boolean = false) = look.face(role, down)
}

/**
 * Aller Text der App. [fixed] lässt ihn unabhängig von der Schriftgrösse des Handys, für Stellen mit festem Platz.
 * [fit] verkleinert ihn, bis er in die Breite passt.
 */
@Composable
fun Txt(
    text: String, modifier: Modifier = Modifier, color: Color = Skin.text, size: TextUnit = 13.sp, weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1, align: TextAlign = TextAlign.Start, fixed: Boolean = true, fit: Boolean = false, glow: Color? = null,
) {
    val look = Skin.look
    val scaled = size * look.textScale
    val used = if (fixed) with(LocalDensity.current) { scaled.value.dp.toSp() } else scaled
    val heavier = if (!look.bold || weight.weight >= 700 || weight.weight < 500) weight else FontWeight(weight.weight + 100)
    BasicText(
        text, modifier,
        TextStyle(
            color = color, fontSize = used, fontWeight = heavier, fontFamily = look.font, textAlign = align, fontFeatureSettings = "tnum", lineHeight = used * 1.25f,
            shadow = glow?.let { Shadow(it, blurRadius = with(LocalDensity.current) { 5.dp.toPx() }) },
        ),
        overflow = TextOverflow.Ellipsis, maxLines = maxLines,
        autoSize = if (fit) TextAutoSize.StepBased(minFontSize = used * 0.6f, maxFontSize = used, stepSize = 0.25.sp) else null,
    )
}
