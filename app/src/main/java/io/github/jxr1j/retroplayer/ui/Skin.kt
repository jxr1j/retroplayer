package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jxr1j.retroplayer.R

/** Farben und Schrift der ganzen App. */
object Skin {
    val ground = Color(0xFF111113)

    val window = Color(0xFF24272C)
    val windowTitle = Color(0xFF1B1C20)
    val windowRim = Color(0xFF3A3B40)
    val seam = Color(0xFF17181C)

    /** Dunkle Felder für Anzeige und Listen. */
    val well = Color(0xFF0D0E12)
    val wellLit = Color(0xFF1B1C20)

    val keyTop = Color(0xFF383C44)
    val keyBottom = Color(0xFF31343C)
    val keyDown = Color(0xFF1F2126)
    val keyEdge = Color(0xFF454851)
    val outline = Color(0xFF131418)

    val text = Color(0xFFF1F2F6)
    val textSoft = Color(0xFFDFE1E6)
    val textDim = Color(0xFF9FA1A8)
    val symbol = Color(0xFFC6C9D0)
    val line = Color(0xFF47484D)

    val lime = Color(0xFF9CFA05)
    val limeDeep = Color(0xFF74C70A)
    val knob = Color(0xFF75D009)
    val orange = Color(0xFFFEA702)
    val curve = Color(0xFFFAB004)

    val gripTop = Color(0xFFCDD0D7)
    val gripBottom = Color(0xFFB4B7BE)

    /** Der Farbverlauf aller Regler, von leise nach laut. */
    val heat = arrayOf(0f to Color(0xFF0CC867), 0.5f to Color(0xFFFCC506), 0.58f to Color(0xFFFABB0C), 1f to Color(0xFFFE1E3D))
    val heatDown = heat.map { (at, color) -> 1f - at to color }.reversed().toTypedArray()

    @OptIn(ExperimentalTextApi::class)
    val font = FontFamily(
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
            Font(R.font.inter, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
        },
    )
}

/**
 * Aller Text der App. [fixed] lässt ihn unabhängig von der Schriftgrösse des Handys, für Stellen mit festem Platz.
 * [fit] verkleinert ihn, bis er in die Breite passt.
 */
@Composable
fun Txt(
    text: String, modifier: Modifier = Modifier, color: Color = Skin.text, size: TextUnit = 13.sp, weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1, align: TextAlign = TextAlign.Start, fixed: Boolean = true, fit: Boolean = false,
) {
    val used = if (fixed) with(LocalDensity.current) { size.value.dp.toSp() } else size
    BasicText(
        text, modifier,
        TextStyle(color = color, fontSize = used, fontWeight = weight, fontFamily = Skin.font, textAlign = align, fontFeatureSettings = "tnum", lineHeight = used * 1.25f),
        overflow = TextOverflow.Ellipsis, maxLines = maxLines,
        autoSize = if (fit) TextAutoSize.StepBased(minFontSize = used * 0.6f, maxFontSize = used, stepSize = 0.25.sp) else null,
    )
}
