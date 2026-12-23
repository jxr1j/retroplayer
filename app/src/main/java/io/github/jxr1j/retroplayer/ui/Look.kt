package io.github.jxr1j.retroplayer.ui

import androidx.annotation.DrawableRes
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Alles, worin sich die Designs unterscheiden. Die Vorgaben sind «Original», die übrigen stehen in Looks.kt.
 * Ein Design ändert nur das Aussehen: Was die Bedienelemente tun, steht nirgends hier.
 */
class Look(
    /** Heller Hintergrund, die Symbole von Android oben sind dann dunkel. */
    val light: Boolean = false,
    val font: FontFamily = INTER,
    /** Gleicht aus, dass manche Schriften schmaler laufen. */
    val textScale: Float = 1f,
    /** Kräftigere Schrift. */
    val bold: Boolean = false,
    /** Platz über dem Player für eine Figur, die über den Rand schaut. */
    val headroom: Dp = 0.dp,

    val ground: Brush = SolidColor(Color(0xFF111113)),
    @DrawableRes val groundTile: Int? = null,
    val window: Brush = SolidColor(Color(0xFF24272C)),
    /** Fläche des Fensters mit der Liste, wo sie anders ist als beim Player. */
    val listWindow: Brush = window,
    @DrawableRes val windowTile: Int? = null,
    /** Gitter hinter den Anzeigen des Players. */
    @DrawableRes val displayTile: Int? = null,
    val windowTitle: Brush = SolidColor(Color(0xFF1B1C20)),
    val windowRim: Brush = SolidColor(Color(0xFF3A3B40)),
    val playerRim: Brush = windowRim,
    val rim: Dp = 1.dp,
    val windowRadius: Dp = 8.dp,
    val seam: Color = Color(0xFF17181C),
    /** Feine Linie über den Tasten. Ohne sie geht dort eine [seam] quer durch. */
    val innerSeam: Color? = null,
    /** Titelleiste des erweiterten Fensters. */
    val advancedTitle: Brush = windowTitle,
    /** Schatten unter Fenstern und Tasten, wie bei einer Zeichnung. */
    val shadow: Color? = null,
    val screws: Boolean = false,
    /** Rasterpunkte in den Ecken der Felder, wie in einem gedruckten Comic. */
    val halftone: Color? = null,
    /** Titelleiste des Players ohne Fenster, quer über den ganzen Bildschirm. */
    val openHeader: Boolean = false,

    val well: Brush = SolidColor(Color(0xFF0D0E12)),
    val wellLit: Color = Color(0xFF1B1C20),
    val wellRim: Brush? = null,
    val wellRadius: Dp = 5.dp,
    /** Feld der Listen, Hinweise und Eingaben, wo es anders ist als bei den Anzeigen. */
    val listWell: Brush = well,
    val listRim: Brush? = wellRim,
    /** Muster hinter Hinweisen in leeren Listen. */
    @DrawableRes val hintTile: Int? = null,
    val inputWell: Brush = listWell,
    val inputRim: Brush? = wellRim,
    val inputShape: InputShape = InputShape.PLAIN,

    val text: Color = Color(0xFFF1F2F6),
    val textSoft: Color = Color(0xFFDFE1E6),
    val textDim: Color = Color(0xFF9FA1A8),
    val symbol: Color = Color(0xFFC6C9D0),
    val line: Color = Color(0xFF47484D),
    /** Was gerade gilt oder spielt. */
    val accent: Color = Color(0xFF9CFA05),
    val accentDeep: Color = Color(0xFF74C70A),
    /** Meldungen und Marken. */
    val signal: Color = Color(0xFFFEA702),
    val signalText: Color = Color(0xFF0D0E12),
    val curve: Color = Color(0xFFFAB004),
    val scrollbar: Color = Color(0xFF454851),
    val picked: Color = Color(0xFF383C44),

    val keyRim: Dp = 1.dp,
    val keyRadius: Dp = 4.dp,
    val rivets: Boolean = false,
    /** Umriss um die Symbole auf den Tasten. */
    val symbolRim: Color? = null,
    /** Das Feld mit dem Tempo reicht bis unter die Tasten daneben. */
    val speedInset: Boolean = false,
    val folderGap: Dp = 0.dp,
    /** Die Tasten je Aufgabe, zuerst normal, dann gedrückt oder gewählt. Was fehlt, sieht aus wie [Role.parent]. */
    val keys: Map<Role, Pair<Face, Face>> = mapOf(
        Role.PLAIN to Pair(
            Face(Color(0xFF383C44), Color(0xFF31343C), text = Color(0xFFDFE1E6), symbol = Color(0xFFC6C9D0), rim = Color(0xFF131418), edge = Color(0xFF454851)),
            Face(Color(0xFF1F2126), text = Color(0xFF9CFA05), symbol = Color(0xFFC6C9D0), rim = Color(0xFF131418)),
        ),
    ),
    /** Tastengruppen, die in einem Stück gebaut sind. */
    val joined: Set<Role> = Role.entries.toSet(),
    val tabs: TabShape = TabShape.JOINED,
    /** Wählt man bei YouTube die Art der Treffer neben dem Suchfeld statt darunter? */
    val kindsBesideSearch: Boolean = false,

    val display: DisplayLook = DisplayLook(dash = true),
    val toggle: ToggleLook = ToggleLook(),
    val advToggle: ToggleLook = toggle,
    val transportHeight: Dp = 44.dp,
    /** Zeichen an TON, A-B und EQ, wenn sie gerade wirken. Ohne ist es ein Punkt. */
    @DrawableRes val inUse: Int? = null,
    /** Pille hinter dem Schalter ADV: Fläche und Rand. */
    val advPill: Pair<Color, Color>? = null,

    val position: TrackLook = TrackLook(),
    val volume: TrackLook = position,
    val tempo: TrackLook = volume,
    /** Regler im erweiterten Fenster. */
    val slider: TrackLook = tempo,
    val gripTop: Color = Color(0xFFCDD0D7),
    val gripBottom: Color = Color(0xFFB4B7BE),
    /** Symbol rechts neben dem Regler fürs Tempo. */
    val tempoSymbol: Symbol = Symbol.GAUGE,
    /** Bild rechts neben den Tasten statt des Symbols. */
    @DrawableRes val emblem: Int? = null,
    @DrawableRes val searchImage: Int? = null,
    @DrawableRes val logo: Int? = null,

    val stickers: Map<Place, List<Sticker>> = emptyMap(),
) {
    /** Das erste Design der App. An ihm ändert sich nichts. */
    val isOriginal get() = keys.size == 1

    fun face(role: Role, down: Boolean): Face {
        var at: Role? = role
        while (at != null) {
            keys[at]?.let { (up, pressed) -> return if (down) pressed else up }
            at = at.parent
        }
        error("Dem Design fehlt die Taste ${Role.PLAIN}.")
    }

    /** Ob [role] eine eigene Taste zeichnet. Ohne steht nur das Symbol da. */
    fun has(role: Role) = role in keys
}

/** Wofür eine Taste da ist. */
enum class Role(val parent: Role? = null) {
    PLAIN,
    TRANSPORT(PLAIN), PREVIOUS(TRANSPORT), PLAY(TRANSPORT), PAUSE(TRANSPORT), STOP(TRANSPORT), NEXT(TRANSPORT), EJECT(TRANSPORT),
    STEP(PLAIN), SPEED(PLAIN), PRESET(PLAIN), CHIP(PLAIN), TAB(PLAIN), KIND(PLAIN), LAST_KIND(KIND),
    /** «ÄNDERN» und andere Tasten, die herausstechen. */
    ACCENT(PLAIN),
    WINDOW(PLAIN), CLOSE(WINDOW),
}

/** Farben einer Taste. [edge] ist die helle Kante oben, [shade] die dunkle unten, [glow] der Schein darum. */
class Face(
    val top: Color, val bottom: Color = top, val text: Color, val symbol: Color = text, val rim: Color,
    val edge: Color? = null, val shade: Color? = null, val glow: Color? = null, val textGlow: Color? = null,
    /** Von links nach rechts statt von oben nach unten. */
    val sideways: Boolean = false,
)

enum class InputShape { PLAIN, BUBBLE, ROUND_BUBBLE }

enum class TabShape { JOINED, FOLDER }

/** Die beiden Anzeigen oben. */
class DisplayLook(
    val height: Dp = 100.dp,
    val time: Color = Color(0xFF9CFA05),
    /** Ziffern aus sieben Balken wie bei einem Radiowecker. */
    val segments: Boolean = false,
    val timeGlow: Color? = null,
    val centered: Boolean = false,
    /** «MIN» und «SEC» mittig unter den Ziffern statt linksbündig. */
    val unitCentered: Boolean = centered,
    val timeSize: Float = 23.5f,
    val unit: Color = Color(0xFF9FA1A8),
    val artist: Color = time,
    val title: Color = artist,
    val titleGlow: Color? = null,
    val titleCentered: Boolean = false,
    val titleSize: Float = 15f,
    /** Gedankenstrich zwischen Interpret und Titel. */
    val dash: Boolean = false,
    val titleStart: Dp = 11.dp,
    val titleEnd: Dp = 11.dp,
    val detail: Color = unit,
    /** Zeilen für die technischen Angaben, damit sie neben der Figur Platz haben. */
    val detailLines: Int = 1,
    /** Leere Felder hinter den Balken des Spektrums. */
    val slots: Color? = Color(0xFF1B1C20),
    val bars: List<Color> = listOf(Color(0xFF9CFA05), Color(0xFF74C70A)),
    val highBars: List<Color> = listOf(Color(0xFFFEA702), Color(0xFFFEA702)),
    /** Linie unter dem Spektrum. */
    val baseline: Color? = null,
    /** Platz rechts vom Spektrum für ein Bild. */
    val spectrumEnd: Dp = 0.dp,
    val titleWell: Brush? = null,
    val titleRim: Brush? = null,
    /** Metallrahmen um beide Anzeigen. */
    val frame: Boolean = false,
    /** Die Zeit als Reiter über dem Titel, der Regler für die Position mit im Feld. */
    val stacked: Boolean = false,
)

class ToggleLook(
    val on: Brush = SolidColor(Color(0xFF0D0E12)),
    val off: Brush = on,
    val rim: Color? = null,
    val knobOn: Color = Color(0xFF75D009),
    val knobOff: Color = knobOn,
    @DrawableRes val knob: Int? = null,
    /** Lämpchen neben dem Knopf: an und aus. */
    val lamp: Pair<Color, Color>? = null,
    val knobRim: Color? = null,
)

/** Die Schiene eines Reglers. Ohne [rest] läuft der Farbverlauf über die ganze Länge, sonst nur bis zum Griff. */
class TrackLook(
    val fill: List<Pair<Float, Color>> = listOf(0f to Color(0xFF0CC867), 0.5f to Color(0xFFFCC506), 0.58f to Color(0xFFFABB0C), 1f to Color(0xFFFE1E3D)),
    val rest: Color? = null,
    val thickness: Dp = 5.dp,
    val rim: Color = Color(0xFF131418),
    val rimWidth: Dp = 1.dp,
    val glow: Color? = null,
    @DrawableRes val grip: Int? = null,
    val gripSize: Dp = 20.dp,
    val ticks: Color? = null,
    /** Leuchtende Kugel statt des Metallgriffs. */
    val orb: Boolean = false,
) {
    /** Derselbe Verlauf von oben nach unten. */
    val fillDown = fill.map { (at, color) -> 1f - at to color }.reversed()
}

/** Wo Verzierungen sitzen. */
enum class Place { PLAYER, TIME, TITLE, LIST_BAR, HINT, SPEED, WINDOW_BODY }

/** Ein Bild ohne Funktion, [width] breit, vom Rand bei [at] um [x] und [y] verschoben. */
class Sticker(@DrawableRes val image: Int, val at: Alignment, val width: Dp, val x: Dp = 0.dp, val y: Dp = 0.dp, val turn: Float = 0f, val mirrored: Boolean = false, val alpha: Float = 1f,
    /** Wird am Rand des Felds abgeschnitten, statt darüber zu ragen. */
    val inside: Boolean = false,
    /** Macht den technischen Angaben Platz, sobald es welche gibt. */
    val idle: Boolean = false,
)
