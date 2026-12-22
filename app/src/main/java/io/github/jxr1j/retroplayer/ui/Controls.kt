package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Ein Fenster mit Titelleiste. [bar] steht rechts in der Leiste, ohne [content] bleibt nur sie übrig. */
@Composable
fun Window(title: String, modifier: Modifier = Modifier, bar: @Composable RowScope.() -> Unit, content: (@Composable ColumnScope.() -> Unit)?) {
    val shape = RoundedCornerShape(8.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(Skin.window).border(1.dp, Skin.windowRim, shape).padding(1.dp)) {
        Row(
            Modifier.fillMaxWidth().height(TITLE_BAR).background(Skin.windowTitle).padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(title, Modifier.weight(1f).semantics { heading() }, size = 13.sp, weight = FontWeight.Medium)
            bar()
        }
        if (content != null) {
            Seam()
            content()
        }
    }
}

val TITLE_BAR = 34.dp

/** Dunkle Trennlinie quer durch ein Fenster. */
@Composable
fun Seam() = Box(Modifier.fillMaxWidth().height(1.dp).background(Skin.seam))

/** Kleiner Knopf rechts in der Titelleiste. */
@Composable
fun WindowButton(symbol: Symbol, description: String, size: Dp = 11.dp, active: Boolean = false, onClick: () -> Unit) = Box(
    Modifier.width(28.dp).fillMaxHeight().clickable(onClick = onClick).semantics { contentDescription = description },
    Alignment.Center,
) { SymbolIcon(symbol, size = size, color = if (active) Skin.lime else Skin.textDim) }

/** Dunkles, abgerundetes Feld. */
fun Modifier.well(): Modifier = clip(RoundedCornerShape(5.dp)).background(Skin.well)

/** Eine Taste. [active] zeigt sie eingedrückt. */
@Composable
fun Key(
    onClick: () -> Unit, modifier: Modifier = Modifier, description: String? = null, enabled: Boolean = true, active: Boolean = false, content: @Composable () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    Box(
        modifier.drawBehind { drawKey(pressed || active) }.keyInput(touch, enabled, description, onClick),
        Alignment.Center,
    ) { content() }
}

private fun Modifier.keyInput(touch: MutableInteractionSource, enabled: Boolean, description: String?, onClick: () -> Unit) =
    clickable(touch, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .then(if (description == null) Modifier else Modifier.semantics { contentDescription = description })
        .alpha(if (enabled) 1f else 0.4f)

private fun DrawScope.drawKey(down: Boolean) {
    val rim = 1.dp.toPx()
    val round = CornerRadius(4.dp.toPx())
    val inner = CornerRadius(3.dp.toPx())
    val area = Size(size.width - 2 * rim, size.height - 2 * rim)
    drawRoundRect(Skin.outline, cornerRadius = round)
    if (down) {
        drawRoundRect(Skin.keyDown, Offset(rim, rim), area, inner)
    } else {
        // Oben eine helle Kante, darunter der leichte Verlauf der Taste.
        drawRoundRect(Skin.keyEdge, Offset(rim, rim), area, inner)
        drawRoundRect(Brush.verticalGradient(listOf(Skin.keyTop, Skin.keyBottom)), Offset(rim, 2 * rim), Size(area.width, area.height - rim), inner)
    }
}

@Composable
fun TextKey(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, active: Boolean = false, size: TextUnit = 11.5.sp, description: String? = null) =
    Key(onClick, modifier, description, enabled, active) { KeyText(text, active, size) }

@Composable
private fun KeyText(text: String, active: Boolean, size: TextUnit) =
    Txt(text, Modifier.padding(horizontal = 4.dp), if (active) Skin.lime else Skin.textSoft, size, FontWeight.Medium, fit = true)

/** Was eine Taste in einer [KeyGroup] tut und wie breit sie im Vergleich zu den anderen ist. */
class GroupKey(
    val description: String, val onClick: () -> Unit, val weight: Float = 1f, val active: Boolean = false, val content: @Composable () -> Unit,
) {
    constructor(text: String, onClick: () -> Unit, weight: Float, active: Boolean, size: TextUnit, description: String = text, dot: Boolean = false) :
        this(description, onClick, weight, active, {
            KeyText(text, active, size)
            if (dot) Box(Modifier.padding(start = 26.dp, bottom = 12.dp).size(4.dp).background(Skin.lime, RoundedCornerShape(2.dp)))
        })
}

/** Mehrere Tasten in einem Stück, mit dünnen Fugen dazwischen. */
@Composable
fun KeyGroup(keys: List<GroupKey>, modifier: Modifier = Modifier) = Row(modifier.drawBehind { drawKey(down = false) }.padding(horizontal = 1.dp)) {
    keys.forEachIndexed { place, key ->
        val touch = remember { MutableInteractionSource() }
        val pressed by touch.collectIsPressedAsState()
        Box(
            Modifier.weight(key.weight).fillMaxHeight()
                .drawBehind {
                    val rim = 1.dp.toPx()
                    if (pressed || key.active) drawRoundRect(Skin.keyDown, Offset(0f, rim), Size(size.width, size.height - 2 * rim), CornerRadius(3.dp.toPx()))
                    if (place > 0) drawRect(Skin.outline, Offset(-rim / 2, rim), Size(rim, size.height - 2 * rim))
                }
                .keyInput(touch, enabled = true, key.description, key.onClick),
            Alignment.Center,
        ) { key.content() }
    }
}

/** Pillenschalter mit Beschriftung. */
@Composable
fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, description: String = label, state: String? = null, size: TextUnit = 11.5.sp) = Row(
    modifier
        .toggleable(on, remember { MutableInteractionSource() }, indication = null, role = Role.Switch, onValueChange = onChange)
        .semantics { contentDescription = description; if (state != null) stateDescription = state },
    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    Box(
        Modifier.size(width = 23.dp, height = 13.dp).drawBehind {
            drawRoundRect(Skin.well, cornerRadius = CornerRadius(this.size.height / 2))
            val radius = 4.5.dp.toPx()
            val inset = this.size.height / 2
            drawCircle(Skin.knob, radius, Offset(if (on) this.size.width - inset else inset, inset))
        },
    )
    Txt(label, color = Skin.textSoft, size = size, weight = FontWeight.Medium)
}

/** Waagrechter Regler mit Farbverlauf, [value] von 0 bis 1. Ziehen verschiebt den Griff, [onTap] meldet ein Antippen. */
@Composable
fun Slider(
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
                            position += amount / (size.width - GRIP.toPx())
                            change(position.coerceIn(0f, 1f))
                        }
                    }
                    .pointerInput(onDoubleTap != null) {
                        detectTapGestures(
                            onTap = { at -> tap?.invoke(((at.x - GRIP.toPx() / 2) / (size.width - GRIP.toPx())).coerceIn(0f, 1f)) },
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
                val middle = size.height / 2
                val travel = size.width - GRIP.toPx()
                val track = 5.dp.toPx()
                drawTrack(Brush.horizontalGradient(*Skin.heat), Offset(0f, middle - track / 2), Size(size.width, track))
                for (mark in marks) {
                    drawRect(Skin.text, Offset(GRIP.toPx() / 2 + mark * travel - 1.dp.toPx(), middle - 7.dp.toPx()), Size(2.dp.toPx(), 14.dp.toPx()))
                }
                drawGrip(Offset(value.coerceIn(0f, 1f) * travel, middle - 9.dp.toPx()), Size(GRIP.toPx(), 18.dp.toPx()))
            },
    )
}

private val GRIP = 11.dp

private fun DrawScope.drawTrack(heat: Brush, at: Offset, area: Size) {
    val rim = 1.dp.toPx()
    val round = CornerRadius(area.minDimension / 2 + rim)
    drawRoundRect(Skin.outline, at - Offset(rim, rim), Size(area.width + 2 * rim, area.height + 2 * rim), round)
    drawRoundRect(heat, at, area, CornerRadius(area.minDimension / 2))
}

private fun DrawScope.drawGrip(at: Offset, area: Size) {
    val rim = 1.dp.toPx()
    drawRoundRect(Skin.outline, at, area, CornerRadius(3.dp.toPx()))
    drawRoundRect(
        Brush.verticalGradient(listOf(Skin.gripTop, Skin.gripBottom), at.y, at.y + area.height),
        at + Offset(rim, rim), Size(area.width - 2 * rim, area.height - 2 * rim), CornerRadius(2.dp.toPx()),
    )
}

/** Senkrechter Regler im Equalizer. [value] in Dezibel von −[range] bis +[range]. */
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
                    position = (position - amount / (size.height - FADER_GRIP.toPx()) * 2 * range).coerceIn(-range.toFloat(), range.toFloat())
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
                val middle = size.width / 2
                val track = 5.dp.toPx()
                val width = 13.dp.toPx()
                drawTrack(Brush.verticalGradient(*Skin.heatDown), Offset(middle - track / 2, 1.dp.toPx()), Size(track, size.height - 2.dp.toPx()))
                drawGrip(Offset(middle - width / 2, faderY(value, range, size.height) - FADER_GRIP.toPx() / 2), Size(width, FADER_GRIP.toPx()))
            },
    )
}

val FADER_GRIP: Dp = 19.dp

/** Mitte des Griffs, von oben gemessen. */
fun DrawScope.faderY(value: Int, range: Int, height: Float): Float =
    FADER_GRIP.toPx() / 2 + (0.5f - value / (2f * range)) * (height - FADER_GRIP.toPx())
