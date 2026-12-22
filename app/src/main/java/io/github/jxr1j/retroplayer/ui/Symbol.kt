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
    NEXT("M4 4.5L15.5 12L4 19.5Z M16.5 4.5H20V19.5H16.5Z"),
    PREVIOUS("M20 4.5L8.5 12L20 19.5Z M4 4.5H7.5V19.5H4Z"),
    SHUFFLE("M2.5 7H5.5C11.5 7 11.5 17 17.5 17H21 M2.5 17H5.5C11.5 17 11.5 7 17.5 7H21 M18 3.8L21.2 7L18 10.2 M18 13.8L21.2 17L18 20.2", 2f),
    REPEAT("M3.5 11.5V9.5A3 3 0 0 1 6.5 6.5H20 M17 3.3L20.2 6.5L17 9.7 M20.5 12.5V14.5A3 3 0 0 1 17.5 17.5H4 M7 14.3L3.8 17.5L7 20.7", 2f),
    REPEAT_ONE("M3.5 11.5V9.5A3 3 0 0 1 6.5 6.5H20 M17 3.3L20.2 6.5L17 9.7 M20.5 12.5V14.5A3 3 0 0 1 17.5 17.5H4 M7 14.3L3.8 17.5L7 20.7 M10.7 10.8L12.6 9.6V14.4", 2f),
    CLOSE("M4 4L20 20M20 4L4 20", 3f),
    MENU("M12 4.5V4.51M12 12V12.01M12 19.5V19.51", 4.5f),
    OPEN("M8 3.5L16.5 12L8 20.5", 2.8f),
    BACK("M16 3.5L7.5 12L16 20.5", 2.8f),
    HANDLE("M2.5 6H21.5M2.5 12H21.5M2.5 18H21.5", 2.2f),
    ;

    val path by lazy { PathParser().parsePathString(data).toPath() }
}

@Composable
fun SymbolIcon(symbol: Symbol, modifier: Modifier = Modifier, size: Dp = 18.dp, color: Color = Retro.ink) = Canvas(modifier.size(size)) {
    scale(this.size.minDimension / 24f, Offset.Zero) {
        drawPath(symbol.path, color, style = if (symbol.line > 0) Stroke(symbol.line, cap = StrokeCap.Round, join = StrokeJoin.Round) else Fill)
    }
}
