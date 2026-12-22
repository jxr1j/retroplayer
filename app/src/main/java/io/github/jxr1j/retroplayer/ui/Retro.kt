package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.jxr1j.retroplayer.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Farben und Schriften: ein mattschwarzes Gehäuse, silberne Tasten, goldene Zierlinien und eine grün leuchtende Anzeige. */
object Retro {
    // Matt heisst: fast kein Verlauf und nur schmale, gedämpfte Kanten.
    val face = Color(0xFF151515)
    val faceTop = Color(0xFF1E1E1E)
    val faceBottom = Color(0xFF191919)
    val light = Color(0xFF484848)
    val dark = Color(0xFF000000)
    val groove = Color(0xFF0C0C0C)

    val keyTop = Color(0xFFD3DAE0)
    val keyBottom = Color(0xFFAAB4BD)
    val keyPressed = Color(0xFF8D98A2)
    val keyLight = Color(0xFFF3F6F9)
    val keyDark = Color(0xFF56606A)
    val ink = Color(0xFF1D2329)

    val goldLight = Color(0xFFF7E8B5)
    val gold = Color(0xFFCBA757)
    val goldDark = Color(0xFF6B5120)

    val label = Color(0xFFE4E7EA)
    val labelDim = Color(0xFF8D959D)

    val well = Color(0xFF000000)
    val listText = Color(0xFF1EE234)
    val listDim = Color(0xFF14A026)
    val listCurrent = Color(0xFFFFFFFF)

    val lcd = Color(0xFF020402)
    val lcdGhost = Color(0xFF0B1D0E)
    val lcdDim = Color(0xFF14A026)
    val lcdGlow = Color(0xFF1FF23A)

    val ledOn = Color(0xFF16E334)
    val ledOff = Color(0xFF1D4A25)
    val amber = Color(0xFFFFC23D)
    val warning = Color(0xFFFF9A7A)

    private val cool = Color(0xFF2FB52A)
    private val warm = Color(0xFFE6CF1F)
    private val hot = Color(0xFFF0701A)

    /** Von Grün über Gelb bis Orange, für Regler und Spektrum. [level] läuft von 0 bis 1. */
    fun heat(level: Float): Color = if (level < 0.5f) lerp(cool, warm, level * 2) else lerp(warm, hot, level * 2 - 1)

    val button = FontFamily(Font(R.font.barlow_medium))
    val small = FontFamily(Font(R.font.silkscreen))
    val screen = FontFamily(Font(R.font.vt323))
}

/** Beschriftung auf dem Gehäuse. Sie passt genau auf die Knöpfe und wächst deshalb nicht mit der Schriftgrösse von Android. */
@Composable
fun Label(
    text: String, modifier: Modifier = Modifier, color: Color = Retro.label, size: TextUnit = 10.sp,
    align: TextAlign = TextAlign.Start,
) = BasicText(
    text, modifier, TextStyle(color = color, fontFamily = Retro.small, fontSize = size.unscaled(), textAlign = align),
    maxLines = 1, overflow = TextOverflow.Clip, softWrap = false,
)

/** Glatte Schrift auf Knöpfen. Wie [Label] wächst sie nicht mit, ausser bei Texten mit Platz ([fixed] = false). */
@Composable
fun ButtonText(text: String, modifier: Modifier = Modifier, color: Color = Retro.ink, size: TextUnit = 13.sp, fixed: Boolean = true) = BasicText(
    text, modifier, TextStyle(color = color, fontFamily = Retro.button, fontSize = if (fixed) size.unscaled() else size, letterSpacing = 0.03.em),
    maxLines = 1, overflow = TextOverflow.Ellipsis,
)

@Composable
private fun TextUnit.unscaled(): TextUnit = with(LocalDensity.current) { value.dp.toSp() }

/** Text auf Anzeige und Listen. [fixed] ist für Zahlen in engen Fenstern, die bei grosser Android-Schrift sonst abgeschnitten wären. */
@Composable
fun ScreenText(
    text: String, modifier: Modifier = Modifier, color: Color = Retro.listText, size: TextUnit = 20.sp,
    maxLines: Int = 1, align: TextAlign = TextAlign.Start, fixed: Boolean = false,
) = BasicText(
    text, modifier, TextStyle(color = color, fontFamily = Retro.screen, fontSize = if (fixed) size.unscaled() else size, textAlign = align),
    maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)

/** Abgeschrägte Kante: erhaben wie ein Knopf oder vertieft wie ein Fenster im Gehäuse. */
fun Modifier.bevel(raised: Boolean = true, face: Color? = null, edge: Dp = 2.dp): Modifier = drawBehind { drawBevel(raised, face, edge) }

fun DrawScope.drawBevel(raised: Boolean, face: Color?, edge: Dp, area: Size = size) {
    val w = edge.toPx()
    if (face != null) {
        drawRect(face, size = area)
    } else {
        val colors = if (raised) listOf(Retro.faceTop, Retro.faceBottom) else listOf(Retro.faceBottom, Retro.face)
        drawRect(Brush.verticalGradient(colors, endY = area.height), size = area)
    }
    drawEdges(if (raised) Retro.light else Retro.dark, if (raised) Retro.dark else Retro.light.copy(alpha = 0.55f), w, area)
}

private fun DrawScope.drawEdges(topLeft: Color, bottomRight: Color, w: Float, area: Size) {
    val upper = Path().apply {
        moveTo(0f, 0f); lineTo(area.width, 0f); lineTo(area.width - w, w); lineTo(w, w); lineTo(w, area.height - w); lineTo(0f, area.height); close()
    }
    val lower = Path().apply {
        moveTo(area.width, area.height); lineTo(0f, area.height); lineTo(w, area.height - w)
        lineTo(area.width - w, area.height - w); lineTo(area.width - w, w); lineTo(area.width, 0f); close()
    }
    drawPath(upper, topLeft)
    drawPath(lower, bottomRight)
}

/** Eine silberne Taste mit dunklem Rand. */
private fun DrawScope.drawKey(pressed: Boolean, area: Size = size, edge: Dp = 1.5.dp) {
    val rim = 1.dp.toPx()
    drawRect(Retro.dark, size = area)
    translate(rim, rim) {
        val inner = Size(area.width - 2 * rim, area.height - 2 * rim)
        drawRect(if (pressed) SolidColor(Retro.keyPressed) else Brush.verticalGradient(listOf(Retro.keyTop, Retro.keyBottom), endY = inner.height), size = inner)
        drawEdges(if (pressed) Retro.keyDark else Retro.keyLight, if (pressed) Retro.keyTop else Retro.keyDark, edge.toPx(), inner)
    }
}

/** Der goldene Griff des Positionsreglers. */
fun DrawScope.drawGold(area: Size) {
    val rim = 1.dp.toPx()
    drawRect(Retro.dark, size = area)
    translate(rim, rim) {
        val inner = Size(area.width - 2 * rim, area.height - 2 * rim)
        drawRect(Brush.verticalGradient(listOf(Retro.goldLight, Retro.gold), endY = inner.height), size = inner)
        drawEdges(Retro.goldLight, Retro.goldDark, 1.5.dp.toPx(), inner)
        val line = 1.5.dp.toPx()
        drawRect(Retro.goldDark, Offset(inner.width * 0.15f, inner.height / 2 - line), Size(inner.width * 0.7f, line))
        drawRect(Color.White.copy(alpha = 0.7f), Offset(inner.width * 0.15f, inner.height / 2), Size(inner.width * 0.7f, line))
    }
}

/** Goldene Doppellinie neben einem Titel. */
@Composable
fun GoldLines(modifier: Modifier = Modifier) = Box(
    modifier.height(8.dp).drawBehind {
        val line = 3.dp.toPx()
        for (top in listOf(0f, size.height - line)) {
            drawRect(Brush.verticalGradient(listOf(Retro.goldLight, Retro.gold, Retro.goldDark), top, top + line), Offset(0f, top), Size(size.width, line))
        }
    },
)

/** Titelleiste eines Abschnitts. */
@Composable
fun TitleBar(text: String, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().height(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    GoldLines(Modifier.weight(1f))
    Label(text)
    GoldLines(Modifier.weight(1f))
}

/** Eine Taste, die beim Drücken einsinkt. [active] lässt sie eingerastet erscheinen, [lamp] zeigt ein Lämpchen in der Ecke. */
@Composable
fun MetalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    active: Boolean = false,
    lamp: Boolean? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val down = pressed || active
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .drawBehind {
                drawKey(down)
                if (lamp != null) drawLamp(lamp, Offset(5.dp.toPx(), 5.dp.toPx() + if (down) 1.dp.toPx() else 0f))
            }
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (description != null) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.offset(y = if (down) 1.dp else 0.dp), Alignment.Center, content = content)
    }
}

@Composable
fun TextButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, active: Boolean = false, lamp: Boolean? = null, size: TextUnit = 13.sp,
) =
    MetalButton(onClick, modifier, enabled = enabled, active = active, lamp = lamp) {
        ButtonText(text.uppercase(), Modifier.padding(horizontal = 4.dp), size = size)
    }

/** Knopf für − und +. Gedrückt halten wiederholt den Schritt. */
@Composable
fun StepButton(symbol: String, description: String, onStep: () -> Unit, modifier: Modifier = Modifier) {
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier
            .drawBehind { drawKey(pressed) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    pressed = true
                    step()
                    val repeating = scope.launch {
                        delay(400)
                        while (true) {
                            step()
                            delay(60)
                        }
                    }
                    waitForUpOrCancellation()
                    repeating.cancel()
                    pressed = false
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = description
                onClick { step(); true }
            },
        contentAlignment = Alignment.Center,
    ) { ButtonText(symbol, Modifier.offset(y = if (pressed) 1.dp else 0.dp), size = 26.sp) }
}

/** Kleines grünes Lämpchen, wie es in der Ecke einer Taste sitzt. */
private fun DrawScope.drawLamp(on: Boolean, at: Offset) {
    val width = 7.dp.toPx()
    val height = 5.dp.toPx()
    val rim = 1.dp.toPx()
    drawRect(Retro.keyDark, at - Offset(rim, rim), Size(width + 2 * rim, height + 2 * rim))
    drawRect(if (on) Retro.ledOn else Retro.ledOff, at, Size(width, height))
    if (on) drawRect(Color.White.copy(alpha = 0.65f), at, Size(width / 2, height / 2))
}

@Composable
fun Led(on: Boolean, modifier: Modifier = Modifier) = Box(modifier.width(7.dp).height(5.dp).drawBehind { drawLamp(on, Offset.Zero) })

/** Kippschalter mit Lämpchen, z. B. für ADV. */
@Composable
fun ToggleSwitch(label: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, description: String = label) = Row(
    modifier
        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Switch) { onChange(!on) }
        .semantics {
            contentDescription = description
            stateDescription = if (on) "ein" else "aus"
        },
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Led(on)
    Label(label.uppercase(), size = 12.sp)
    Box(
        Modifier.width(44.dp).height(24.dp).drawBehind {
            drawBevel(raised = false, face = Retro.groove, edge = 2.dp)
            val lever = Size(size.width / 2, size.height - 4.dp.toPx())
            translate(left = if (on) size.width / 2 - 2.dp.toPx() else 2.dp.toPx(), top = 2.dp.toPx()) {
                drawKey(pressed = false, lever)
                for (i in 0..2) drawRect(Retro.keyDark, Offset(lever.width / 2 + (i - 1) * 4.dp.toPx() - 1, lever.height * 0.28f), Size(1.dp.toPx(), lever.height * 0.44f))
            }
        },
    )
}

/**
 * Schieberegler in einer Rille. [value] läuft von 0 bis 1.
 *
 * Der Griff folgt der Bewegung des Fingers und springt beim Berühren nicht. So lassen sich feine Werte treffen.
 * @param tint färbt die Rille. Ohne Farbe ist es der breite Regler mit goldenem Griff.
 * @param onTap springt zur angetippten Stelle, sofern gesetzt.
 */
@Composable
fun MetalSlider(
    value: Float,
    onChange: (Float) -> Unit,
    description: String,
    valueText: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    marks: List<Float> = emptyList(),
    onFinished: () -> Unit = {},
    onTap: ((Float) -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
) {
    val grip = if (tint == null) GOLD_GRIP else GRIP
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val finished by rememberUpdatedState(onFinished)
    val tap by rememberUpdatedState(onTap)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .systemGestureExclusion()
            .then(
                if (!enabled) Modifier
                else Modifier
                    .pointerInput(Unit) {
                        var position = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { position = current },
                            onDragEnd = { finished() },
                            onDragCancel = { finished() },
                        ) { event, amount ->
                            event.consume()
                            position += amount / (size.width - grip.toPx())
                            change(position.coerceIn(0f, 1f))
                        }
                    }
                    .pointerInput(onDoubleTap != null) {
                        detectTapGestures(
                            onTap = { at -> tap?.invoke(((at.x - grip.toPx() / 2) / (size.width - grip.toPx())).coerceIn(0f, 1f)) },
                            onDoubleTap = if (doubleTap == null) null else { _ -> doubleTap?.invoke() },
                        )
                    },
            )
            .semantics {
                contentDescription = description
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                if (enabled) setProgress { target -> change(target.coerceIn(0f, 1f)); finished(); true }
            }
            .drawBehind {
                val travel = size.width - grip.toPx()
                val left = value.coerceIn(0f, 1f) * travel
                val middle = size.height / 2
                if (tint == null) {
                    val height = minOf(size.height, 20.dp.toPx())
                    translate(top = middle - height / 2) { drawBevel(raised = false, face = Retro.groove, edge = 1.5.dp, area = Size(size.width, height)) }
                    for (mark in marks) {
                        drawRect(Retro.lcdGlow, Offset(grip.toPx() / 2 + mark * travel - 1.dp.toPx(), middle - height / 2), Size(2.dp.toPx(), height))
                    }
                    translate(left, middle - height / 2 + 1.dp.toPx()) { drawGold(Size(grip.toPx(), height - 2.dp.toPx())) }
                } else {
                    for (mark in marks) {
                        drawRect(Retro.labelDim, Offset(grip.toPx() / 2 + mark * travel - 0.5.dp.toPx(), middle - 14.dp.toPx()), Size(1.dp.toPx(), 28.dp.toPx()))
                    }
                    drawColoredGroove(tint, Offset(0f, middle - 4.5.dp.toPx()), Size(size.width, 9.dp.toPx()))
                    val height = minOf(size.height, 24.dp.toPx())
                    translate(left, middle - height / 2) {
                        drawKey(pressed = false, Size(grip.toPx(), height))
                        for (i in -1..1) drawRect(Retro.keyDark, Offset(grip.toPx() / 2 + i * 4.dp.toPx() - 0.75.dp.toPx(), height * 0.28f), Size(1.5.dp.toPx(), height * 0.44f))
                    }
                }
            },
    )
}

/** Farbige Rille mit abgerundeten Enden, oben dunkler, als läge sie vertieft. */
private fun DrawScope.drawColoredGroove(tint: Color, at: Offset, area: Size) {
    val rim = 1.dp.toPx()
    fun round(size: Size) = CornerRadius(size.minDimension / 2)
    drawRoundRect(Retro.light, at + Offset(0f, rim), area, round(area))
    drawRoundRect(Retro.dark, at, area, round(area))
    val inner = Size(area.width - 2 * rim, area.height - 2 * rim)
    drawRoundRect(tint, at + Offset(rim, rim), inner, round(inner))
    val across = area.height > area.width
    val shade = Size(if (across) inner.width / 3 else inner.width, if (across) inner.height else inner.height / 3)
    drawRoundRect(Color.Black.copy(alpha = 0.28f), at + Offset(rim, rim), shade, round(shade))
}

private val GRIP = 24.dp
private val GOLD_GRIP = 48.dp

/** Senkrechter Regler für ein Equalizer-Band. [value] in Dezibel von −[range] bis +[range]. */
@Composable
fun Fader(value: Int, range: Int, onChange: (Int) -> Unit, description: String, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Box(
        modifier
            .pointerInput(range) {
                var position = 0f
                detectVerticalDragGestures(onDragStart = { position = current.toFloat() }) { event, amount ->
                    event.consume()
                    position = (position - amount / (size.height - FADER_THUMB.toPx()) * 2 * range).coerceIn(-range.toFloat(), range.toFloat())
                    change(Math.round(position))
                }
            }
            .pointerInput(range) { detectTapGestures(onDoubleTap = { change(0) }) }
            .semantics {
                contentDescription = description
                stateDescription = "$value Dezibel"
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), -range.toFloat()..range.toFloat(), 2 * range - 1)
                setProgress { target -> change(Math.round(target).coerceIn(-range, range)); true }
            }
            .drawBehind {
                val thumb = FADER_THUMB.toPx()
                val travel = size.height - thumb
                val middle = size.width / 2
                val dash = Size(5.dp.toPx(), 1.5.dp.toPx())
                for (at in listOf(0f, 0.5f, 1f)) {
                    for (left in listOf(0f, size.width - dash.width)) drawRect(Retro.labelDim, Offset(left, thumb / 2 + at * travel - dash.height / 2), dash)
                }
                drawColoredGroove(Retro.heat((value + range) / (2f * range)), Offset(middle - 4.dp.toPx(), 0f), Size(8.dp.toPx(), size.height))
                val width = minOf(size.width - 8.dp.toPx(), 20.dp.toPx())
                translate(middle - width / 2, (1 - (value + range) / (2f * range)) * travel) {
                    drawKey(pressed = false, Size(width, thumb))
                    val hole = Size(7.dp.toPx(), 6.dp.toPx())
                    drawRect(Retro.keyDark, Offset((width - hole.width) / 2, (thumb - hole.height) / 2), hole, style = Stroke(1.5.dp.toPx()))
                }
            },
    )
}

val FADER_THUMB = 16.dp
