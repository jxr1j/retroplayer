package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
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
fun Window(title: String, modifier: Modifier = Modifier, kind: WindowKind = WindowKind.LIST, bar: @Composable RowScope.() -> Unit, content: (@Composable ColumnScope.() -> Unit)?) {
    val look = Skin.look
    val main = kind == WindowKind.PLAYER
    if (main && look.openHeader) return OpenWindow(title, modifier, bar, content)
    val shape = RoundedCornerShape(look.windowRadius)
    Box(modifier.fillMaxWidth(), propagateMinConstraints = true) {
        Column(
            Modifier.fillMaxWidth().dropShadow(look.shadow, look.windowRadius).clip(shape).background(if (main) look.window else look.listWindow).tiled(look.windowTile)
                .border(look.rim, if (main) look.playerRim else look.windowRim, shape).padding(look.rim),
        ) {
            Box(Modifier.fillMaxWidth().height(TITLE_BAR).background(if (kind == WindowKind.ADVANCED) look.advancedTitle else look.windowTitle).clipToBounds()) {
                if (kind == WindowKind.LIST && content != null) Stickers(Place.LIST_BAR)
                TitleBar(title, main, bar)
            }
            if (content != null) {
                Seam()
                Box(propagateMinConstraints = true) {
                    if (main) Box(Modifier.matchParentSize()) { Stickers(Place.WINDOW_BODY) }
                    Column { content() }
                }
            }
        }
        if (main) Box(Modifier.matchParentSize()) { Stickers(Place.PLAYER) }
        if (look.screws) Box(Modifier.matchParentSize()) { Screws(inset = 4.dp) }
    }
}

/** Der Player ohne Fensterrahmen oben: Die Titelleiste geht über den ganzen Bildschirm, darunter liegt das Feld. */
@Composable
private fun OpenWindow(title: String, modifier: Modifier, bar: @Composable RowScope.() -> Unit, content: (@Composable ColumnScope.() -> Unit)?) {
    val look = Skin.look
    val shape = RoundedCornerShape(look.windowRadius)
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().height(TITLE_BAR + 4.dp).drawBehind {
                val beyond = 8.dp.toPx()
                drawRect(look.seam, Offset(-beyond, size.height - look.rim.toPx()), Size(size.width + 2 * beyond, look.rim.toPx()))
            },
        ) {
            TitleBar(title, main = true, bar)
            Stickers(Place.PLAYER)
        }
        if (content != null) {
            Box(
                Modifier.padding(top = 7.dp).fillMaxWidth().dropShadow(look.shadow, look.windowRadius).clip(shape).background(look.window).border(look.rim, look.windowRim, shape).padding(look.rim),
            ) {
                Box(Modifier.matchParentSize()) { Stickers(Place.WINDOW_BODY) }
                Column { content() }
            }
        }
    }
}

@Composable
private fun TitleBar(title: String, main: Boolean, bar: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxSize().padding(start = if (Skin.look.screws) 16.dp else 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically,
) {
    if (main) Skin.look.logo?.let { Image(painterResource(it), contentDescription = null, Modifier.padding(end = 6.dp).size(22.dp)) }
    if (main && Skin.look.openHeader) {
        Row(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Txt(title.substringBefore(' '), size = 14.sp, weight = FontWeight.Medium)
            Txt(title.substringAfter(' '), color = Skin.textDim, size = 10.5.sp)
        }
    } else Txt(title, Modifier.weight(1f).semantics { heading() }, size = 13.sp, weight = FontWeight.Medium)
    bar()
}

private fun Modifier.dropShadow(color: Color?, radius: Dp) = if (color == null) this else drawBehind {
    drawRoundRect(color, Offset(1.5.dp.toPx(), 2.5.dp.toPx()), size, CornerRadius(radius.toPx()))
}

val TITLE_BAR = 34.dp

enum class WindowKind { PLAYER, ADVANCED, LIST }

/** Trennlinie quer durch ein Fenster. [soft] ist die feine zwischen zwei Reihen von Tasten. */
@Composable
fun Seam(soft: Boolean = false) {
    val look = Skin.look
    if (soft && look.innerSeam != null) Box(Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(1.dp).background(look.innerSeam))
    else Box(Modifier.fillMaxWidth().height(look.rim).background(look.seam))
}

/** Kleiner Knopf rechts in der Titelleiste. Ohne [framed] steht nur das Symbol da. */
@Composable
fun WindowButton(symbol: Symbol, description: String, size: Dp = 11.dp, active: Boolean = false, framed: Boolean = true, onClick: () -> Unit) {
    val look = Skin.look
    val face = if (framed && look.has(Role.WINDOW)) look.face(if (symbol == Symbol.CLOSE) Role.CLOSE else Role.WINDOW, active) else null
    Box(
        Modifier.width(28.dp).fillMaxHeight().clickable(onClick = onClick).semantics { contentDescription = description },
        Alignment.Center,
    ) {
        if (face != null) Box(Modifier.size(22.dp).drawBehind { drawKey(face, look) })
        SymbolIcon(symbol, size = if (face != null) 10.dp else size, color = if (active) look.accent else face?.symbol ?: if (look.light) look.symbol else look.textDim)
    }
}

/** Eine Taste. [active] zeigt sie eingedrückt. */
@Composable
fun Key(
    onClick: () -> Unit, modifier: Modifier = Modifier, description: String? = null, enabled: Boolean = true, active: Boolean = false, role: Role = Role.PLAIN, content: @Composable () -> Unit,
) {
    val look = Skin.look
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    Box(
        modifier.drawBehind { drawKey(look.face(role, pressed || active), look, rivets = true, shadow = true) }.keyInput(touch, enabled, description, onClick),
        Alignment.Center,
    ) { content() }
}

private fun Modifier.keyInput(touch: MutableInteractionSource, enabled: Boolean, description: String?, onClick: () -> Unit) =
    clickable(touch, indication = null, enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
        .then(if (description == null) Modifier else Modifier.semantics { contentDescription = description })
        .alpha(if (enabled) 1f else 0.4f)

@Composable
fun TextKey(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, active: Boolean = false, size: TextUnit = 11.5.sp, description: String? = null, role: Role = Role.PLAIN) =
    Key(onClick, modifier, description, enabled, active, role) { KeyText(text, Skin.face(role, active), size) }

@Composable
private fun KeyText(text: String, face: Face, size: TextUnit) =
    Txt(text, Modifier.padding(horizontal = 4.dp), face.text, size, FontWeight.Medium, fit = true, glow = face.textGlow)

/** Ein Symbol auf einer Taste mit der Aufgabe [role]. */
@Composable
fun KeySymbol(symbol: Symbol, role: Role = Role.PLAIN, size: Dp = 18.dp) =
    SymbolIcon(symbol, size = size, color = Skin.face(role).symbol, rim = Skin.look.symbolRim?.takeIf { symbol.line == 0f })

/** Was eine Taste in einer [KeyGroup] tut und wie breit sie im Vergleich zu den anderen ist. */
class GroupKey(
    val description: String, val onClick: () -> Unit, val weight: Float = 1f, val active: Boolean = false, val role: Role? = null, val content: @Composable () -> Unit,
) {
    var text: String? = null
        private set
    var size: TextUnit = 11.5.sp
        private set
    var dot = false
        private set

    constructor(text: String, onClick: () -> Unit, weight: Float, active: Boolean, size: TextUnit, description: String = text, dot: Boolean = false, role: Role? = null) :
        this(description, onClick, weight, active, role, {}) {
        this.text = text
        this.size = size
        this.dot = dot
    }
}

/** Mehrere Tasten mit derselben Aufgabe: je nach Design in einem Stück mit dünnen Fugen, einzeln oder als Reiter. */
@Composable
fun KeyGroup(keys: List<GroupKey>, modifier: Modifier = Modifier, role: Role = Role.PLAIN, gap: Dp = 5.dp) {
    val look = Skin.look
    val folder = role == Role.TAB && look.tabs == TabShape.FOLDER
    val joined = role in look.joined && !folder
    Row(
        when {
            joined -> modifier.drawBehind { drawKey(look.face(role, false), look, shadow = true) }.padding(horizontal = look.keyRim)
            // Die Linie, auf der die Reiter stehen, reicht bis an den Rand des Fensters.
            folder -> modifier.drawBehind { drawRect(look.windowRim, Offset(-12.dp.toPx(), size.height - look.rim.toPx()), Size(size.width + 24.dp.toPx(), look.rim.toPx())) }
            else -> modifier
        },
        Arrangement.spacedBy(if (joined) 0.dp else if (folder) look.folderGap else gap),
    ) {
        keys.forEachIndexed { place, key ->
            val touch = remember { MutableInteractionSource() }
            val pressed by touch.collectIsPressedAsState()
            val own = key.role ?: role
            Box(
                Modifier.weight(key.weight).fillMaxHeight()
                    .drawBehind {
                        val down = pressed || key.active
                        val face = look.face(own, down)
                        when {
                            folder -> {
                                val foot = if (down) 0f else look.rim.toPx()
                                if (face.top.alpha > 0f) drawKey(face, look, area = Size(size.width, size.height - foot), corners = Corners(bottom = false))
                            }
                            joined -> {
                                val rim = look.keyRim.toPx()
                                // Beim Original sind auch die inneren Ecken einer gedrückten Taste rund.
                                val corners = if (look.isOriginal) Corners() else Corners(start = place == 0, end = place == keys.lastIndex)
                                if (down || own != role) drawFace(face, Offset(0f, rim), Size(size.width, size.height - 2 * rim), (look.keyRadius - look.keyRim).toPx(), corners)
                                if (place > 0) drawRect(look.face(role, false).rim, Offset(-rim / 2, rim), Size(rim, size.height - 2 * rim))
                            }
                            else -> drawKey(face, look, rivets = true, shadow = true)
                        }
                    }
                    .keyInput(touch, enabled = true, key.description, key.onClick),
                Alignment.Center,
            ) {
                key.text?.let { KeyText(it, look.face(own, key.active), key.size) }
                val mark = look.inUse
                if (key.dot && mark != null) Image(painterResource(mark), contentDescription = null, Modifier.align(Alignment.TopEnd).offset(3.dp, (-3).dp).size(10.dp))
                else if (key.dot) Box(Modifier.padding(start = 26.dp, bottom = 12.dp).size(4.dp).background(if (look.light) look.signal else look.accent, RoundedCornerShape(2.dp)))
                key.content()
            }
        }
    }
}

/** Pillenschalter mit Beschriftung. [pill] legt eine zweite Pille um beides. */
@Composable
fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, description: String = label, state: String? = null, size: TextUnit = 11.5.sp, pill: Pair<Color, Color>? = null, look: ToggleLook = Skin.look.toggle) = Row(
    modifier
        .toggleable(on, remember { MutableInteractionSource() }, indication = null, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange)
        .semantics { contentDescription = description; if (state != null) stateDescription = state }
        .then(
            if (pill == null) Modifier
            else Modifier.wrapContentHeight().height(22.dp).background(pill.first, CircleShape).border(1.3.dp, pill.second, CircleShape).padding(start = 5.dp, end = 7.dp),
        ),
    Arrangement.spacedBy(if (pill == null) 6.dp else 4.dp), Alignment.CenterVertically,
) {
    val knob = look.knob?.let { painterResource(it) }
    Box(
        Modifier.size(width = 23.dp, height = 13.dp).drawBehind {
            val inset = this.size.height / 2
            drawRoundRect(if (on) look.on else look.off, cornerRadius = CornerRadius(inset))
            if (look.rim != null) drawRoundRect(look.rim, cornerRadius = CornerRadius(inset), style = Stroke(1.2.dp.toPx()))
            val center = Offset(if (on) this.size.width - inset else inset, inset)
            look.lamp?.let { (lit, dark) ->
                val lamp = Offset(this.size.width - center.x, inset)
                if (on) drawCircle(lit.copy(alpha = 0.35f), 4.5.dp.toPx(), lamp)
                drawCircle(if (on) lit else dark, 2.6.dp.toPx(), lamp)
            }
            if (knob != null) {
                val side = 12.dp.toPx()
                translate(center.x - side / 2, center.y - side / 2) { with(knob) { draw(Size(side, side), alpha = if (on || look.lamp != null) 1f else 0.6f) } }
            } else {
                drawCircle(if (on) look.knobOn else look.knobOff, 4.5.dp.toPx(), center)
                if (look.knobRim != null) drawCircle(look.knobRim, 4.5.dp.toPx(), center, style = Stroke(1.dp.toPx()))
            }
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
    track: TrackLook = Skin.look.slider,
    onFinished: () -> Unit = {},
    onTap: ((Float) -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val finished by rememberUpdatedState(onFinished)
    val tap by rememberUpdatedState(onTap)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val look = Skin.look
    val grip = track.grip?.let { painterResource(it) }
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
                val thickness = track.thickness.toPx()
                val at = Offset(0f, middle - thickness / 2)
                val reached = GRIP.toPx() / 2 + value.coerceIn(0f, 1f) * travel
                if (track.ticks != null) drawTicks(track.ticks, reached, middle)
                if (track.rest == null) {
                    drawTrack(track, Brush.horizontalGradient(*track.fill.toTypedArray()), at, Size(size.width, thickness))
                } else {
                    drawTrack(track, SolidColor(track.rest), at, Size(size.width, thickness))
                    val filled = Size(reached.coerceAtLeast(thickness), thickness)
                    if (track.glow != null) drawGlow(track.glow, Path().apply { addRoundRect(RoundRect(Rect(at, filled), CornerRadius(thickness / 2))) })
                    drawRoundRect(Brush.horizontalGradient(*track.fill.toTypedArray(), startX = 0f, endX = filled.width), at, filled, CornerRadius(thickness / 2))
                }
                for (mark in marks) {
                    drawRect(look.text, Offset(GRIP.toPx() / 2 + mark * travel - 1.dp.toPx(), middle - 7.dp.toPx()), Size(2.dp.toPx(), 14.dp.toPx()))
                }
                when {
                    grip != null -> {
                        val wide = track.gripSize.toPx()
                        val high = wide * grip.intrinsicSize.height / grip.intrinsicSize.width
                        translate(reached - wide / 2, middle - high / 2) { with(grip) { draw(Size(wide, high)) } }
                    }
                    track.orb -> drawOrb(track, Offset(reached, middle))
                    else -> drawGrip(look, Offset(value.coerceIn(0f, 1f) * travel, middle - 9.dp.toPx()), Size(GRIP.toPx(), 18.dp.toPx()))
                }
            },
    )
}

private val GRIP = 11.dp

private fun DrawScope.drawTrack(track: TrackLook, heat: Brush, at: Offset, area: Size) {
    val rim = track.rimWidth.toPx()
    val round = CornerRadius(area.minDimension / 2 + rim)
    drawRoundRect(track.rim, at - Offset(rim, rim), Size(area.width + 2 * rim, area.height + 2 * rim), round)
    drawRoundRect(heat, at, area, CornerRadius(area.minDimension / 2))
}

/** Kleine Striche über und unter der Schiene, so weit der Regler offen ist. */
private fun DrawScope.drawTicks(color: Color, until: Float, middle: Float) {
    val step = 6.dp.toPx()
    var x = step
    while (x < until) {
        for (y in listOf(middle - 9.dp.toPx(), middle + 6.dp.toPx())) drawRect(color, Offset(x, y), Size(0.9.dp.toPx(), 3.dp.toPx()))
        x += step
    }
}

/** Leuchtende Kugel als Griff. */
private fun DrawScope.drawOrb(track: TrackLook, center: Offset) {
    val radius = track.gripSize.toPx() / 2
    val (first, last) = track.fill.first().second to track.fill.last().second
    for (ring in 1..3) drawCircle(last.copy(alpha = 0.16f), radius + ring * 1.6.dp.toPx(), center)
    drawCircle(Brush.linearGradient(listOf(first, last), center - Offset(radius, radius), center + Offset(radius, radius)), radius, center)
    drawCircle(Color(0xFF141B2B), radius * 0.72f, center)
    drawCircle(Brush.linearGradient(listOf(first, last), center - Offset(radius, radius), center + Offset(radius, radius)), radius * 0.5f, center)
}

private fun DrawScope.drawGrip(look: Look, at: Offset, area: Size) {
    val rim = 1.dp.toPx()
    drawRoundRect(look.position.rim, at, area, CornerRadius(3.dp.toPx()))
    drawRoundRect(
        Brush.verticalGradient(listOf(look.gripTop, look.gripBottom), at.y, at.y + area.height),
        at + Offset(rim, rim), Size(area.width - 2 * rim, area.height - 2 * rim), CornerRadius(2.dp.toPx()),
    )
}

/** Senkrechter Regler im Equalizer. [value] in Dezibel von −[range] bis +[range]. */
@Composable
fun Fader(value: Int, range: Int, onChange: (Int) -> Unit, description: String, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val look = Skin.look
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
                drawTrack(look.slider, Brush.verticalGradient(*look.slider.fillDown.toTypedArray()), Offset(middle - track / 2, 1.dp.toPx()), Size(track, size.height - 2.dp.toPx()))
                drawGrip(look, Offset(middle - width / 2, faderY(value, range, size.height) - FADER_GRIP.toPx() / 2), Size(width, FADER_GRIP.toPx()))
            },
    )
}

val FADER_GRIP: Dp = 19.dp

/** Mitte des Griffs, von oben gemessen. */
fun DrawScope.faderY(value: Int, range: Int, height: Float): Float =
    FADER_GRIP.toPx() / 2 + (0.5f - value / (2f * range)) * (height - FADER_GRIP.toPx())
