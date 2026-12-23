package io.github.jxr1j.retroplayer.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Die Verzierungen des Designs an dieser Stelle, um [scale] verkleinert. Sie dürfen über den Rand ragen und nehmen keine Berührung an. */
@Composable
fun BoxScope.Stickers(place: Place, scale: Float = 1f, idle: Boolean = true) {
    val look = Skin.look
    for (sticker in look.stickers[place].orEmpty()) {
        if (sticker.idle && !idle) continue
        val painter = painterResource(sticker.image)
        val width = sticker.width * scale
        val height = width * (painter.intrinsicSize.height / painter.intrinsicSize.width)
        Image(
            painter, contentDescription = null,
            Modifier.matchParentSize().then(if (sticker.inside) Modifier.padding(look.rim).clipToBounds() else Modifier)
                .wrapContentSize(sticker.at, unbounded = true).absoluteOffset(sticker.x * scale, sticker.y * scale).size(width, height).graphicsLayer {
                scaleX = if (sticker.mirrored) -1f else 1f
                rotationZ = sticker.turn
                alpha = sticker.alpha
            },
        )
    }
}

/** Legt ein kleines Bild nahtlos als Muster aus. */
@Composable
fun Modifier.tiled(@DrawableRes image: Int?): Modifier {
    if (image == null) return this
    val bitmap = ImageBitmap.imageResource(image)
    val brush = remember(bitmap) { ShaderBrush(ImageShader(bitmap, TileMode.Repeated, TileMode.Repeated)) }
    return background(brush)
}

/** Ein Feld mit Rand und Verzierungen. Der Inhalt liegt darüber und wird nicht abgeschnitten. */
@Composable
fun Panel(place: Place?, modifier: Modifier, well: Brush, rim: Brush?, framed: Boolean = false, scale: Float = 1f, @DrawableRes tile: Int? = null, idle: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val look = Skin.look
    Box(modifier) {
        if (framed) MetalFrame()
        Box(Modifier.matchParentSize().padding(if (framed) FRAME else 0.dp).well(well, rim, tile = tile).halftone(look.halftone))
        if (place != null) Box(Modifier.matchParentSize().padding(if (framed) FRAME else 0.dp)) { Stickers(place, scale, idle) }
        Box(Modifier.matchParentSize().padding(if (framed) 4.dp else 0.dp), content = content)
    }
}

private val FRAME = 7.dp

/** Verschraubter Metallrahmen um eine Anzeige. */
@Composable
private fun BoxScope.MetalFrame() {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier.matchParentSize().clip(shape).tiled(Skin.look.windowTile)
            .background(Brush.verticalGradient(listOf(Color(0x668A8578), Color(0x33524F47), Color(0x66706B60)))).border(1.2.dp, Color(0xFF0C0B0A), shape),
    )
    Screws(inset = 1.dp)
}

/** Vier Schrauben in den Ecken. */
@Composable
fun BoxScope.Screws(inset: Dp, size: Dp = 7.dp) {
    val screw = painterResource(io.github.jxr1j.retroplayer.R.drawable.screw)
    for (corner in listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomStart, Alignment.BottomEnd)) {
        Image(screw, contentDescription = null, Modifier.align(corner).padding(inset).size(size))
    }
}

/** Abgerundetes Feld, wie es zum Design passt. */
@Composable
fun Modifier.well(fill: Brush = Skin.look.well, rim: Brush? = Skin.look.wellRim, radius: Dp = Skin.look.wellRadius, @DrawableRes tile: Int? = null): Modifier {
    val shape = RoundedCornerShape(radius)
    return clip(shape).background(fill).tiled(tile).then(if (rim == null) Modifier else Modifier.border(Skin.look.rim, rim, shape))
}

/** Hintergrund eines Eingabefelds, bei gezeichneten Designs als Sprechblase. */
@Composable
fun Modifier.inputWell(): Modifier {
    val look = Skin.look
    if (look.inputShape == InputShape.PLAIN) return well(look.inputWell, look.inputRim)
    return drawBehind {
        val round = look.inputShape == InputShape.ROUND_BUBBLE
        val rim = look.rim.toPx()
        val tail = 7.dp.toPx()
        val body = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size).deflate(rim / 2), CornerRadius(if (round) size.height / 2 else 7.dp.toPx()))) }
        val tip = Path().apply {
            if (round) {
                moveTo(5.dp.toPx(), size.height * 0.62f)
                quadraticTo(4.dp.toPx(), size.height * 0.95f, -2.dp.toPx(), size.height + 1.dp.toPx())
                quadraticTo(8.dp.toPx(), size.height, 14.dp.toPx(), size.height - 4.dp.toPx())
            } else {
                moveTo(14.dp.toPx(), size.height - 3.dp.toPx())
                quadraticTo(17.dp.toPx(), size.height + tail * 0.5f, 12.dp.toPx(), size.height + tail)
                quadraticTo(22.dp.toPx(), size.height + tail * 0.6f, 25.dp.toPx(), size.height - 3.dp.toPx())
            }
            close()
        }
        val bubble = Path.combine(androidx.compose.ui.graphics.PathOperation.Union, body, tip)
        drawPath(bubble, look.inputWell)
        drawPath(bubble, look.windowRim, style = Stroke(rim, join = StrokeJoin.Round))
    }
}

/** Rasterpunkte, die zu zwei Ecken hin grösser werden. */
fun Modifier.halftone(color: Color?): Modifier = if (color == null) this else drawBehind {
    val step = 3.4.dp.toPx()
    val reach = 26.dp.toPx()
    for (corner in listOf(Offset(size.width, 0f), Offset(0f, size.height))) {
        val towardsX = if (corner.x == 0f) 1 else -1
        val towardsY = if (corner.y == 0f) 1 else -1
        for (row in 0 until (reach / step).toInt()) for (column in 0 until (2 * reach / step).toInt()) {
            val distance = (row * step) / reach + (column * step) / (2 * reach)
            if (distance >= 1f) continue
            val shift = if (row % 2 == 0) 0f else step / 2
            drawCircle(color, step * 0.46f * (1f - distance), Offset(corner.x + towardsX * (column * step + shift), corner.y + towardsY * row * step))
        }
    }
}

/** Welche Ecken einer Taste rund sind. */
class Corners(val start: Boolean = true, val end: Boolean = true, val bottom: Boolean = true)

private fun DrawScope.shape(at: Offset, area: Size, radius: Float, corners: Corners) = Path().apply {
    val on = CornerRadius(radius)
    val off = CornerRadius.Zero
    addRoundRect(
        RoundRect(
            Rect(at, area), topLeft = if (corners.start) on else off, topRight = if (corners.end) on else off,
            bottomRight = if (corners.end && corners.bottom) on else off, bottomLeft = if (corners.start && corners.bottom) on else off,
        ),
    )
}

/** Zeichnet eine ganze Taste: Schatten, Schein, Rand und Fläche. */
fun DrawScope.drawKey(face: Face, look: Look, at: Offset = Offset.Zero, area: Size = size, corners: Corners = Corners(), rivets: Boolean = false, shadow: Boolean = false) {
    val rim = look.keyRim.toPx()
    val radius = look.keyRadius.toPx()
    if (shadow && look.shadow != null) drawPath(shape(at + Offset(1.dp.toPx(), 2.dp.toPx()), area, radius, corners), look.shadow)
    face.glow?.let { drawGlow(it, shape(at, area, radius, corners)) }
    drawPath(shape(at, area, radius, corners), face.rim)
    drawFace(face, at + Offset(rim, rim), Size(area.width - 2 * rim, area.height - (if (corners.bottom) 2 else 1) * rim), (radius - rim).coerceAtLeast(0f), corners)
    if (rivets && look.rivets && area.width > 26.dp.toPx() && area.height > 28.dp.toPx()) {
        val inset = 4.8.dp.toPx()
        for (x in listOf(at.x + inset, at.x + area.width - inset)) for (y in listOf(at.y + inset, at.y + area.height - inset)) {
            drawCircle(Color(0xFF12110F), 1.9.dp.toPx(), Offset(x, y))
            drawCircle(Color(0xFF8D8371), 1.2.dp.toPx(), Offset(x, y))
        }
    }
}

/** Nur die Fläche einer Taste, für einzelne Felder in einer [KeyGroup]. */
fun DrawScope.drawFace(face: Face, at: Offset, area: Size, radius: Float, corners: Corners) {
    val edge = if (face.edge == null) 0f else 1.dp.toPx()
    val shade = if (face.shade == null) 0f else 2.dp.toPx()
    if (face.shade != null) drawPath(shape(at, area, radius, corners), face.shade)
    if (face.edge != null) drawPath(shape(at, Size(area.width, area.height - shade), radius, corners), face.edge)
    val colors = listOf(face.top, face.bottom)
    val brush = if (face.sideways) Brush.horizontalGradient(colors) else Brush.verticalGradient(colors)
    drawPath(shape(at + Offset(0f, edge), Size(area.width, area.height - shade - edge), radius, corners), brush)
}

/** Weicher Schein um eine Form. */
fun DrawScope.drawGlow(color: Color, path: Path, step: Dp = 2.4.dp) {
    for (width in 1..4) drawPath(path, color.copy(alpha = 0.1f), style = Stroke(width * step.toPx(), join = StrokeJoin.Round))
}
