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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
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

/** Farben und Schriften: ein mattschwarzes Gehäuse, eine grün leuchtende Anzeige und bernsteinfarbene Lämpchen. */
object Retro {
    // Matt heisst: fast kein Verlauf und nur schmale, gedämpfte Kanten.
    val face = Color(0xFF151515)
    val faceTop = Color(0xFF1E1E1E)
    val faceBottom = Color(0xFF191919)
    val light = Color(0xFF484848)
    val dark = Color(0xFF000000)
    val groove = Color(0xFF0C0C0C)

    val label = Color(0xFFC4CAD0)
    val labelDim = Color(0xFF8D959D)

    val well = Color(0xFF0A0A0A)
    val wellSelected = Color(0xFF1A2A20)
    val listText = Color(0xFFDDE1E4)
    val listDim = Color(0xFF8F989F)

    val lcd = Color(0xFF07130B)
    val lcdGhost = Color(0xFF0E2416)
    val lcdDim = Color(0xFF2FB45A)
    val lcdGlow = Color(0xFF5CFF8A)

    val ledOn = Color(0xFFFFB52E)
    val ledOff = Color(0xFF4A3A1C)
    val warning = Color(0xFFFF9A7A)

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
fun ButtonText(text: String, modifier: Modifier = Modifier, color: Color = Retro.label, size: TextUnit = 13.sp, fixed: Boolean = true) = BasicText(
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
    val topLeft = Path().apply {
        moveTo(0f, 0f); lineTo(area.width, 0f); lineTo(area.width - w, w); lineTo(w, w); lineTo(w, area.height - w); lineTo(0f, area.height); close()
    }
    val bottomRight = Path().apply {
        moveTo(area.width, area.height); lineTo(0f, area.height); lineTo(w, area.height - w)
        lineTo(area.width - w, area.height - w); lineTo(area.width - w, w); lineTo(area.width, 0f); close()
    }
    drawPath(topLeft, if (raised) Retro.light else Retro.dark)
    drawPath(bottomRight, if (raised) Retro.dark else Retro.light.copy(alpha = 0.55f))
}

/** Ein Metallknopf, der beim Drücken einsinkt. [active] lässt ihn eingerastet erscheinen. */
@Composable
fun MetalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    active: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val down = pressed || active
    Box(
        modifier
            .bevel(raised = !down)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (description != null) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.offset(y = if (down) 1.dp else 0.dp).alpha(if (enabled) 1f else 0.35f), Alignment.Center, content = content)
    }
}

@Composable
fun TextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, active: Boolean = false, size: TextUnit = 13.sp) =
    MetalButton(onClick, modifier, enabled = enabled, active = active) {
        ButtonText(text.uppercase(), Modifier.padding(horizontal = 4.dp), if (active) Retro.ledOn else Retro.label, size)
    }

/** Knopf für − und +. Gedrückt halten wiederholt den Schritt. */
@Composable
fun StepButton(symbol: String, description: String, onStep: () -> Unit, modifier: Modifier = Modifier) {
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier
            .bevel(raised = !pressed)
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

/** Kleines Lämpchen. */
@Composable
fun Led(on: Boolean, modifier: Modifier = Modifier) = Box(
    modifier.size(8.dp).drawBehind {
        if (on) drawCircle(Brush.radialGradient(listOf(Retro.ledOn.copy(alpha = 0.55f), Color.Transparent), radius = size.width * 1.4f), size.width * 1.4f)
        drawRect(Retro.dark, Offset(-1.dp.toPx(), -1.dp.toPx()), Size(size.width + 2.dp.toPx(), size.height + 2.dp.toPx()))
        drawRect(if (on) Retro.ledOn else Retro.ledOff)
        if (on) drawRect(Color.White.copy(alpha = 0.6f), size = Size(size.width / 2, size.height / 2))
    },
)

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
    Label(label.uppercase(), color = if (on) Retro.ledOn else Retro.label, size = 12.sp)
    Box(
        Modifier.width(44.dp).height(24.dp).drawBehind {
            drawBevel(raised = false, face = Retro.groove, edge = 2.dp)
            val lever = Size(size.width / 2, size.height - 4.dp.toPx())
            translate(left = if (on) size.width / 2 - 2.dp.toPx() else 2.dp.toPx(), top = 2.dp.toPx()) {
                drawBevel(raised = true, face = null, edge = 2.dp, area = lever)
                for (i in 0..2) drawRect(Retro.light, Offset(lever.width / 2 + (i - 1) * 4.dp.toPx() - 1, lever.height * 0.28f), Size(1.dp.toPx(), lever.height * 0.44f))
            }
        },
    )
}

/**
 * Schieberegler in einer Rille. [value] läuft von 0 bis 1.
 *
 * Der Griff folgt der Bewegung des Fingers und springt beim Berühren nicht. So lassen sich feine Werte treffen.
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
    marks: List<Float> = emptyList(),
    onFinished: () -> Unit = {},
    onTap: ((Float) -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
) {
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
                            position += amount / (size.width - THUMB.toPx())
                            change(position.coerceIn(0f, 1f))
                        }
                    }
                    .pointerInput(onDoubleTap != null) {
                        detectTapGestures(
                            onTap = { at -> tap?.invoke(((at.x - THUMB.toPx() / 2) / (size.width - THUMB.toPx())).coerceIn(0f, 1f)) },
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
                val thumb = THUMB.toPx()
                val travel = size.width - thumb
                val middle = size.height / 2
                for (mark in marks) {
                    val x = thumb / 2 + mark * travel
                    drawRect(Retro.labelDim, Offset(x - 0.5.dp.toPx(), middle - 13.dp.toPx()), Size(1.dp.toPx(), 26.dp.toPx()))
                }
                translate(top = middle - 3.dp.toPx()) { drawBevel(raised = false, face = Retro.well, edge = 1.5.dp, area = Size(size.width, 6.dp.toPx())) }
                val height = minOf(size.height, 26.dp.toPx())
                translate(left = value.coerceIn(0f, 1f) * travel, top = middle - height / 2) {
                    drawBevel(raised = true, face = null, edge = 2.dp, area = Size(thumb, height))
                    drawRect(Retro.dark, Offset(thumb / 2 - 1.dp.toPx(), height * 0.25f), Size(1.dp.toPx(), height * 0.5f))
                    drawRect(Retro.light, Offset(thumb / 2, height * 0.25f), Size(1.dp.toPx(), height * 0.5f))
                }
            },
    )
}

private val THUMB = 22.dp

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
                drawRect(Retro.labelDim, Offset(middle - 9.dp.toPx(), size.height / 2 - 0.5.dp.toPx()), Size(18.dp.toPx(), 1.dp.toPx()))
                translate(left = middle - 2.5.dp.toPx()) { drawBevel(raised = false, face = Retro.well, edge = 1.dp, area = Size(5.dp.toPx(), size.height)) }
                val y = (1 - (value + range) / (2f * range)) * travel
                val width = minOf(size.width - 4.dp.toPx(), 24.dp.toPx())
                translate(left = middle - width / 2, top = y) {
                    drawBevel(raised = true, face = null, edge = 1.5.dp, area = Size(width, thumb))
                    drawRect(if (value == 0) Retro.labelDim else Retro.ledOn, Offset(4.dp.toPx(), thumb / 2 - 0.75.dp.toPx()), Size(width - 8.dp.toPx(), 1.5.dp.toPx()))
                }
            },
    )
}

private val FADER_THUMB = 14.dp
