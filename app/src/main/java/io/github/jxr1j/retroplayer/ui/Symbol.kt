package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Glatte Symbole für Knöpfe, gezeichnet auf einem Feld von 24 × 24: als Linie mit der Stärke [line] oder gefüllt, wenn sie 0 ist. */
enum class Symbol(data: String, val line: Float = 0f) {
    PLAY("M5 3L21 12L5 21Z"),
    PAUSE("M4.5 3.5H10V20.5H4.5Z M14 3.5H19.5V20.5H14Z"),
    STOP("M4.5 4.5H19.5V19.5H4.5Z"),
    NEXT("M2 4.5L12 12L2 19.5Z M12 4.5L22 12L12 19.5Z"),
    PREVIOUS("M22 4.5L12 12L22 19.5Z M12 4.5L2 12L12 19.5Z"),
    EJECT("M12 3L21 14H3Z M3 17H21V21H3Z"),
    CLOSE("M3 3L21 21M21 3L3 21", 2.2f),
    MINIMIZE("M2 20H22", 2.6f),
    MAXIMIZE("M3 3H21V21H3Z", 2.4f),
    MENU("M12 4.5V4.51M12 12V12.01M12 19.5V19.51", 4f),
    OPEN("M8 3.5L16.5 12L8 20.5", 2.2f),
    BACK("M16 3.5L7.5 12L16 20.5", 2.2f),
    SEARCH("M17 10.5A6.5 6.5 0 1 1 4 10.5A6.5 6.5 0 1 1 17 10.5 M15.3 15.3L21 21", 2f),
    FOLDER("M2.5 5.5H9.5L12 8H21.5V19.5H2.5Z", 1.8f),
    NOTE("M9 17.5V5L20 3V15.5 M9 17.5A3 3 0 1 1 3 17.5A3 3 0 1 1 9 17.5 M20 15.5A3 3 0 1 1 14 15.5A3 3 0 1 1 20 15.5", 1.8f),
    DISC("M21.5 12A9.5 9.5 0 1 1 2.5 12A9.5 9.5 0 1 1 21.5 12 M15 12A3 3 0 1 1 9 12A3 3 0 1 1 15 12", 1.8f),
    PERSON("M16.5 7.5A4.5 4.5 0 1 1 7.5 7.5A4.5 4.5 0 1 1 16.5 7.5 M3.5 21C3.5 16.5 7 14.5 12 14.5C17 14.5 20.5 16.5 20.5 21", 1.8f),
    SPEAKER("M2 9H6L12 4V20L6 15H2Z"),
    SPEAKER_WAVES("M15.5 9C17 10.7 17 13.3 15.5 15 M18.5 6.5C21.6 9.6 21.6 14.4 18.5 17.5", 1.8f),
    BARS("M2 9V15 M6 7V17 M10 5V19 M14 3V21 M18 6V18 M22 9V15", 1.5f),
    DIAL("M12 2.5V10 M15.6 5.3A8 8 0 1 1 8.4 5.3", 1.8f),
    GAUGE("M2.5 18A9.5 9.5 0 0 1 21.5 18 M12 6V12.5", 1.8f),
    TACHO("M3.2 19A9.8 9.8 0 1 1 20.8 19 M12 16.5L16.8 9.8 M11 16.5H13", 1.8f),
    HEADPHONES("M4 15V12.5A8 8 0 0 1 20 12.5V15 M3.5 14.5H7V20.5H5.5Q3.5 20.5 3.5 18Z M20.5 14.5H17V20.5H18.5Q20.5 20.5 20.5 18Z", 1.8f),
    GUITAR("M20.3 1.2L22.8 3.7L21 5.6L19.9 5.2L14.6 10.5C16.6 9.8 17.4 11.4 16 12.9C14.6 14.3 14.6 15.2 14.3 16.9C13.7 20.4 10.6 22.8 7 22.6C3.6 22.4 1.6 20.4 1.4 17C1.2 13.4 3.6 10.3 7.1 9.7C8.8 9.4 9.7 9.4 11.1 8C12.6 6.6 14.2 7.4 13.5 9.4L18.8 4.1L18.4 3Z M6.4 14.8L5 16.2L8 19.2L9.4 17.8Z"),
    PALETTE("M12 2.5A9.5 9.5 0 1 0 12 21.5C14 21.5 14.5 20 13.8 18.7C13 17 14 15.5 16 15.5H18.5C20.5 15.5 21.5 14 21.5 12A9.5 9.5 0 0 0 12 2.5 M7 11.5V11.510M10 7.2V7.210M15 7.2V7.210M17.8 11V11.010", 1.9f),
    APERTURE("M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12 M16.8 12A4.8 4.8 0 1 1 7.2 12A4.8 4.8 0 1 1 16.8 12 M11.17 7.27Q12.60 3.42 19.88 5.84 M16.24 9.75Q20.34 9.92 20.29 17.59 M15.45 15.33Q16.56 19.29 9.24 21.61 M9.90 16.31Q6.47 18.59 2.01 12.35 M7.25 11.33Q4.03 8.78 8.58 2.60", 1.1f),
    ;

    val path by lazy { PathParser().parsePathString(data).toPath() }
}

@Composable
fun SymbolIcon(symbol: Symbol, modifier: Modifier = Modifier, size: Dp = 18.dp, color: Color = Skin.symbol, rim: Color? = null) = Canvas(modifier.size(size)) {
    scale(this.size.minDimension / 24f, Offset.Zero) {
        if (rim != null) drawPath(symbol.path, rim, style = Stroke(4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val line = if (Skin.look.bold) symbol.line * 1.2f else symbol.line
        drawPath(symbol.path, color, style = if (line > 0) Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round) else Fill)
    }
}
