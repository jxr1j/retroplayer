package io.github.jxr1j.retroplayer.ui

import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jxr1j.retroplayer.R
import io.github.jxr1j.retroplayer.playback.Design

private val WEIGHTS = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

@OptIn(ExperimentalTextApi::class)
private fun variable(font: Int) = FontFamily(WEIGHTS.map { Font(font, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) })

val INTER = variable(R.font.inter)
private val ASAP by lazy { variable(R.font.asap) }
private val ARCHIVO by lazy { variable(R.font.archivo) }
private val BARLOW by lazy { FontFamily(WEIGHTS.map { Font(R.font.barlow, it) }) }

private fun color(rgb: Long) = Color(0xFF000000 or rgb)
private fun fill(rgb: Long) = SolidColor(color(rgb))
private fun down(vararg rgb: Long) = Brush.verticalGradient(rgb.map(::color))
private fun across(vararg rgb: Long) = Brush.horizontalGradient(rgb.map(::color))
private fun diagonal(vararg rgb: Long) = Brush.linearGradient(rgb.map(::color), Offset.Zero, Offset.Infinite)

private val INK = color(0x15130F)

private val ORIGINAL by lazy { Look() }

/** Gemeinsam für alle gezeichneten Designs: schwarzer Rand, unten eine dunklere Kante. */
private fun drawn(rgb: Long, shade: Long, text: Color = INK, symbol: Color = text, edge: Long? = null) =
    Face(color(rgb), text = text, symbol = symbol, rim = INK, edge = edge?.let(::color), shade = color(shade))

private val TIGER by lazy {
    val cream = color(0xFFF3DC)
    val orange = drawn(0xFB9A31, 0xE27A18, edge = 0xFFB968)
    val yellow = drawn(0xFDC93C, 0xEBA62A, edge = 0xFFE27E)
    val red = drawn(0xD6352F, 0xAE2420, cream, edge = 0xEA6A5C)
    val pressed = drawn(0xE88420, 0xE88420, cream)
    Look(
        light = true, font = ASAP, textScale = 1.06f, bold = true, headroom = 16.dp,
        ground = down(0xFCCB82, 0xFBCF8A), window = fill(0xFFE0A0), listWindow = fill(0xFFF4DC),
        windowTitle = down(0xFFA53F, 0xFB952B), windowRim = SolidColor(INK), rim = 1.8.dp, windowRadius = 9.dp, seam = INK,
        shadow = Color(0x40A0641E), halftone = Color(0x30E88A1E),
        well = fill(0xFFF39B), wellLit = color(0xFFE3A8), wellRim = SolidColor(INK), wellRadius = 7.dp,
        listWell = fill(0xFFF9E8), inputWell = fill(0xFFFCF0), inputShape = InputShape.ROUND_BUBBLE,
        text = INK, textSoft = INK, textDim = color(0x6B5636), symbol = color(0x4A4036), line = color(0xB99A63),
        accent = color(0xC62B25), accentDeep = color(0xF3A04A), signal = color(0xC62B25), signalText = cream, curve = color(0xC62B25),
        scrollbar = color(0xE9A24C), picked = color(0xFFD27F),
        keyRim = 1.6.dp, keyRadius = 6.dp, symbolRim = INK,
        keys = mapOf(
            Role.PLAIN to (orange to pressed),
            Role.TRANSPORT to (drawn(0xFB9A31, 0xE27A18, symbol = cream, edge = 0xFFB968) to pressed),
            Role.PAUSE to (red to drawn(0xA82420, 0xA82420, cream)), Role.STOP to (red to drawn(0xA82420, 0xA82420, cream)),
            Role.SPEED to (yellow to yellow), Role.PRESET to (yellow to orange), Role.CHIP to (yellow to orange),
            Role.TAB to (drawn(0xFFD08A, 0xFFD08A) to drawn(0xD6352F, 0xD6352F, cream)),
            Role.KIND to (orange to drawn(0xD6352F, 0xC02E28, cream)),
            Role.ACCENT to (red to drawn(0xA82420, 0xA82420, cream)),
            Role.WINDOW to (yellow to orange),
        ),
        joined = setOf(Role.TAB, Role.KIND), tabs = TabShape.FOLDER,
        innerSeam = color(0xC9A868), transportHeight = 38.dp,
        display = DisplayLook(
            height = 86.dp, titleSize = 13f, detailLines = 2, time = INK, timeSize = 27f, unitCentered = true, baseline = color(0xB9A25E), spectrumEnd = 36.dp, unit = INK, artist = color(0xC62B25), title = INK, detail = color(0x6B5636), slots = null, titleEnd = 11.dp,
            bars = listOf(color(0xFB9A31), color(0xE27A18)), highBars = listOf(color(0xD6352F), color(0xC62B25)),
        ),
        toggle = ToggleLook(fill(0xFFD08A), fill(0xFFF3DC), INK, color(0xD6352F), color(0xB9A88A), knobRim = INK),
        advPill = color(0xFFDFA0) to INK,
        position = TrackLook(listOf(0f to color(0xFB9A31), .62f to color(0xFFD24A), .64f to color(0xF5772F), .82f to color(0xD6352F), 1f to color(0xD6352F)), thickness = 6.dp, rim = INK, rimWidth = 1.5.dp, grip = R.drawable.grip_fish, gripSize = 29.dp),
        volume = TrackLook(listOf(0f to color(0xFB9A31), 1f to color(0xF58A22)), color(0x57544F), 6.dp, INK, 1.5.dp, grip = R.drawable.grip_paw, gripSize = 19.dp),
        tempo = TrackLook(listOf(0f to color(0xFFD24A), 1f to color(0xF58A22)), color(0x57544F), 6.dp, INK, 1.5.dp, grip = R.drawable.grip_fish, gripSize = 28.dp),
        slider = TrackLook(listOf(0f to color(0xFFD24A), 1f to color(0xF58A22)), color(0x57544F), 6.dp, INK, 1.5.dp, grip = R.drawable.grip_paw, gripSize = 19.dp),
        gripTop = cream, gripBottom = color(0xF3D9A4), tempoSymbol = Symbol.TACHO, emblem = R.drawable.vinyl_paw,
        stickers = mapOf(
            Place.PLAYER to listOf(Sticker(R.drawable.cat_peek, Alignment.TopStart, 47.dp, 103.dp, (-7).dp)),
            Place.WINDOW_BODY to listOf(
                Sticker(R.drawable.stripes, Alignment.TopStart, 62.dp), Sticker(R.drawable.stripes, Alignment.TopEnd, 62.dp, mirrored = true),
            ),
            Place.TIME to listOf(Sticker(R.drawable.yarn, Alignment.BottomEnd, 38.dp, (-3).dp, 3.dp)),
            Place.TITLE to listOf(Sticker(R.drawable.cat_sleep, Alignment.BottomEnd, 92.dp, 2.dp, 6.dp)),
            Place.LIST_BAR to listOf(Sticker(R.drawable.stripes, Alignment.TopEnd, 140.dp, y = (-6).dp, mirrored = true)),
            Place.HINT to listOf(
                Sticker(R.drawable.tape, Alignment.TopStart, 24.dp, (-6).dp, (-6).dp), Sticker(R.drawable.tape, Alignment.TopEnd, 24.dp, 6.dp, (-6).dp, mirrored = true),
                Sticker(R.drawable.tape, Alignment.BottomStart, 24.dp, (-6).dp, 6.dp, turn = 90f), Sticker(R.drawable.tape, Alignment.BottomEnd, 24.dp, 6.dp, 6.dp),
                Sticker(R.drawable.cat_dream, Alignment.BottomEnd, 112.dp, (-14).dp, 3.dp),
            ),
        ),
    )
}

private val BELLO by lazy {
    val paper = color(0xFFFDF6)
    val white = drawn(0xFFFDF6, 0xE6DFCF)
    val sand = drawn(0xFBEFD1, 0xE8D7AE)
    val red = drawn(0xDC3B34, 0xB92A25, paper, edge = 0xEE6E62)
    val yellow = drawn(0xFDD04B, 0xE9AE2E, edge = 0xFFE58E)
    val redDown = drawn(0xB92A25, 0xB92A25, paper)
    Look(
        light = true, font = ASAP, textScale = 1.06f, bold = true, headroom = 20.dp,
        ground = fill(0xFBF8EF), window = fill(0xFDFAF2), windowTitle = fill(0x92C8F0), windowRim = SolidColor(INK), rim = 1.8.dp, windowRadius = 8.dp, seam = INK,
        halftone = Color(0x38D8B878),
        well = fill(0xF8EBCB), wellLit = color(0xF6E5BC), wellRim = SolidColor(INK), wellRadius = 6.dp, listWell = fill(0xFAF0D6),
        inputWell = fill(0xFFFFFF), inputShape = InputShape.BUBBLE,
        text = INK, textSoft = INK, textDim = color(0x5F584A), symbol = color(0x3D3A35), line = color(0xBDB49E),
        accent = color(0xC42F29), accentDeep = color(0xFDD04B), signal = color(0xC42F29), signalText = paper, curve = color(0xC42F29),
        scrollbar = color(0x92C8F0), picked = color(0xCDE6F8),
        keyRim = 1.6.dp, keyRadius = 6.dp, symbolRim = INK,
        keys = mapOf(
            Role.PLAIN to (white to yellow),
            Role.TRANSPORT to (red to redDown), Role.PLAY to (drawn(0xFDD04B, 0xE9AE2E, symbol = color(0xDC3B34), edge = 0xFFE58E) to drawn(0xE9AE2E, 0xE9AE2E, symbol = color(0xDC3B34))),
            Role.SPEED to (yellow to yellow), Role.CHIP to (white to sand),
            Role.TAB to (drawn(0xFDD04B, 0xFDD04B) to drawn(0xDC3B34, 0xDC3B34, paper)),
            Role.KIND to (sand to Face(color(0xDC3B34), text = color(0xFFDC6A), rim = INK, edge = color(0xFDD04B), shade = color(0xFDD04B))),
            Role.ACCENT to (red to redDown), Role.WINDOW to (white to yellow), Role.CLOSE to (drawn(0xDC3B34, 0xB92A25) to redDown),
        ),
        joined = setOf(Role.KIND), tabs = TabShape.FOLDER, folderGap = 4.dp,
        innerSeam = color(0xC9C2B0), advancedTitle = fill(0xFDFAF2), transportHeight = 38.dp,
        display = DisplayLook(
            height = 86.dp, titleSize = 12.5f, detailLines = 2, time = INK, timeSize = 27f, centered = true, unit = INK, artist = color(0xC42F29), title = INK, titleStart = 57.dp, titleEnd = 9.dp, detail = color(0x5F584A), slots = null,
            bars = listOf(color(0x92C8F0), color(0x5FA6DB)), highBars = listOf(color(0xDC3B34), color(0xC42F29)),
        ),
        toggle = ToggleLook(fill(0xFDD04B), fill(0xFBEFD1), INK, color(0xDC3B34), color(0xFFFFFF), knobRim = INK),
        advPill = color(0xFBEFD1) to INK,
        position = TrackLook(listOf(0f to color(0xDC3B34), 1f to color(0xDC3B34)), color(0xFBCE49), 6.dp, INK, 1.5.dp, grip = R.drawable.grip_paw, gripSize = 19.dp),
        volume = TrackLook(listOf(0f to color(0x89C0EB), 1f to color(0x89C0EB)), color(0xF2E4C7), 6.dp, INK, 1.5.dp, grip = R.drawable.grip_bone, gripSize = 29.dp),
        tempo = TrackLook(listOf(0f to color(0x89C0EB), 1f to color(0x89C0EB)), color(0xF2E4C7), 6.dp, INK, 1.5.dp, grip = R.drawable.grip_paw, gripSize = 19.dp),
        gripTop = color(0xFFFDF6), gripBottom = color(0xF3E4C6), tempoSymbol = Symbol.HEADPHONES, emblem = R.drawable.vinyl_notes, searchImage = R.drawable.magnifier,
        stickers = mapOf(
            Place.PLAYER to listOf(Sticker(R.drawable.dog_peek, Alignment.TopStart, 44.dp, 103.dp, (-9).dp)),
            Place.TIME to listOf(
                Sticker(R.drawable.notes, Alignment.TopStart, 13.dp, 7.dp, 7.dp), Sticker(R.drawable.note, Alignment.TopEnd, 9.dp, (-8).dp, 7.dp), Sticker(R.drawable.note, Alignment.BottomStart, 8.dp, 9.dp, (-26).dp),
            ),
            Place.TITLE to listOf(Sticker(R.drawable.dog_dance, Alignment.BottomStart, 57.dp, (-3).dp, 3.dp), Sticker(R.drawable.bird, Alignment.BottomEnd, 24.dp, (-5).dp, 2.dp, mirrored = true)),
            Place.SPEED to listOf(Sticker(R.drawable.note, Alignment.TopEnd, 9.dp, (-2).dp, (-5).dp)),
            Place.LIST_BAR to listOf(Sticker(R.drawable.bird_fly, Alignment.CenterEnd, 46.dp, (-92).dp)),
            Place.HINT to listOf(Sticker(R.drawable.dog_sit, Alignment.BottomStart, 70.dp, 16.dp, 7.dp), Sticker(R.drawable.bird_dream, Alignment.BottomEnd, 62.dp, (-20).dp, (-46).dp)),
        ),
    )
}

private val BELLO_WINTER by lazy {
    val white = color(0xFFFFFF)
    val grey = drawn(0xEDF1F4, 0xC9D3DA, edge = 0xFFFFFF)
    val dark = drawn(0xCBD5DB, 0xB6C2CA)
    val red = drawn(0xD23330, 0xAF2523, white, edge = 0xE66B62)
    val redFlat = drawn(0xD23330, 0xD23330, white)
    val plain = Face(Color.Transparent, text = INK, rim = Color.Transparent)
    Look(
        light = true, font = ASAP, textScale = 1.06f, bold = true, openHeader = true, headroom = 14.dp,
        ground = down(0xFFFFFF, 0xE8ECEF, 0xE6EAEE), window = fill(0xFFFFFF), windowTitle = fill(0xD1D9DD), windowRim = SolidColor(INK), rim = 1.6.dp, windowRadius = 2.dp, seam = INK,
        shadow = color(0xC9D3DA),
        well = fill(0xFBF9F1), wellLit = color(0xE4ECF1), wellRim = SolidColor(INK), wellRadius = 2.dp, listWell = fill(0xF4F9FB), inputWell = fill(0xFFFFFF),
        text = INK, textSoft = INK, textDim = color(0x59626A), symbol = color(0x24262A), line = color(0xB4C0C8),
        accent = color(0xB3221F), accentDeep = color(0xC2CDD1), signal = color(0xB3221F), signalText = white, curve = color(0xB3221F),
        scrollbar = color(0xB6C2CA), picked = color(0xD5E0E7),
        keyRim = 1.5.dp, keyRadius = 6.dp,
        keys = mapOf(
            Role.PLAIN to (grey to dark), Role.SPEED to (red to red),
            Role.TAB to (plain to redFlat), Role.KIND to (grey to red), Role.ACCENT to (red to drawn(0xAF2523, 0xAF2523, white)),
        ),
        joined = emptySet(), tabs = TabShape.FOLDER, folderGap = 2.dp, kindsBesideSearch = true,
        innerSeam = Color.Transparent, transportHeight = 38.dp,
        display = DisplayLook(
            titleSize = 13.5f, time = INK, timeSize = 23f, centered = true, unit = INK, artist = color(0x7D1512), title = INK, titleStart = 15.dp, titleEnd = 132.dp, detail = color(0x59626A), slots = null, stacked = true,
            bars = listOf(color(0x9DB6C9), color(0x7F9DB4)), highBars = listOf(color(0xD23330), color(0xD23330)),
        ),
        toggle = ToggleLook(fill(0xFFFFFF), fill(0xDCE4E9), INK, color(0xD23330), color(0x9AA8B2)),
        position = TrackLook(listOf(0f to color(0xBCC8CE), 1f to color(0xBCC8CE)), color(0xE1E6EA), 6.dp, INK, 1.4.dp, grip = R.drawable.grip_bone_tilt, gripSize = 25.dp),
        tempo = TrackLook(listOf(0f to color(0xBCC8CE), 1f to color(0xBCC8CE)), color(0xE1E6EA), 6.dp, INK, 1.4.dp, grip = R.drawable.grip_paw, gripSize = 18.dp),
        gripTop = white, gripBottom = color(0xDCE4E9), tempoSymbol = Symbol.HEADPHONES, emblem = R.drawable.vinyl_notes, logo = R.drawable.bird_winter,
        stickers = mapOf(
            Place.PLAYER to listOf(Sticker(R.drawable.dog_winter, Alignment.TopStart, 38.dp, 126.dp, (-8).dp)),
            Place.WINDOW_BODY to listOf(
                Sticker(R.drawable.notes, Alignment.TopCenter, 13.dp, (-62).dp, 15.dp), Sticker(R.drawable.flake, Alignment.TopCenter, 13.dp, (-49).dp, 30.dp), Sticker(R.drawable.flake, Alignment.TopCenter, 8.dp, (-47).dp, 10.dp),
                Sticker(R.drawable.note, Alignment.TopCenter, 9.dp, 50.dp, 10.dp), Sticker(R.drawable.note, Alignment.TopCenter, 9.dp, 66.dp, 22.dp), Sticker(R.drawable.flake, Alignment.TopCenter, 10.dp, 48.dp, 36.dp),
            ),
            Place.TIME to listOf(Sticker(R.drawable.snow_small, Alignment.TopStart, 30.dp, (-4).dp, (-3).dp), Sticker(R.drawable.snow_small, Alignment.TopEnd, 36.dp, 4.dp, (-3).dp, mirrored = true)),
            Place.TITLE to listOf(
                Sticker(R.drawable.snow_ground, Alignment.BottomCenter, 420.dp, inside = true),
                Sticker(R.drawable.snow, Alignment.TopStart, 112.dp, (-5).dp, (-6).dp), Sticker(R.drawable.snow_small, Alignment.TopEnd, 62.dp, 5.dp, (-6).dp, mirrored = true),
                Sticker(R.drawable.flake, Alignment.TopStart, 11.dp, 8.dp, 13.dp), Sticker(R.drawable.flake, Alignment.TopEnd, 11.dp, (-10).dp, 14.dp), Sticker(R.drawable.flake, Alignment.TopEnd, 8.dp, (-12).dp, 46.dp),
                Sticker(R.drawable.dog_walk, Alignment.BottomEnd, 62.dp, (-52).dp, (-32).dp), Sticker(R.drawable.bird_winter, Alignment.BottomEnd, 30.dp, (-16).dp, (-34).dp, mirrored = true),
                Sticker(R.drawable.notes, Alignment.TopEnd, 11.dp, (-122).dp, 20.dp), Sticker(R.drawable.note, Alignment.TopEnd, 8.dp, (-34).dp, 24.dp),
            ),
            Place.HINT to listOf(
                Sticker(R.drawable.snow_ground, Alignment.BottomCenter, 420.dp, y = 6.dp, inside = true), Sticker(R.drawable.snow, Alignment.TopStart, 112.dp, (-5).dp, (-6).dp), Sticker(R.drawable.snow_small, Alignment.TopEnd, 62.dp, 5.dp, (-6).dp, mirrored = true),
                Sticker(R.drawable.flake, Alignment.TopStart, 13.dp, 16.dp, 18.dp), Sticker(R.drawable.flake, Alignment.TopStart, 9.dp, 52.dp, 26.dp), Sticker(R.drawable.flake, Alignment.TopStart, 10.dp, 84.dp, 16.dp), Sticker(R.drawable.flake, Alignment.TopEnd, 10.dp, (-18).dp, 20.dp),
                Sticker(R.drawable.dog_winter, Alignment.BottomEnd, 66.dp, (-40).dp, (-8).dp), Sticker(R.drawable.bird_winter, Alignment.BottomEnd, 34.dp, (-9).dp, (-8).dp, mirrored = true),
            ),
        ),
    )
}

private val ANIME by lazy {
    val cyan = color(0x3FE0F5)
    val slate = Face(color(0x2D394B), color(0x202938), text = color(0xD5DCE8), symbol = color(0xC3CDDC), rim = color(0x43516A), edge = color(0x364359))
    val hollow = Face(color(0x1C2432), text = color(0xC3CDDC), rim = color(0x43516A))
    val lit = Face(color(0x2B3850), text = cyan, symbol = cyan, rim = cyan, textGlow = cyan)
    Look(
        ground = down(0x0A0E15, 0x0D131D), window = down(0x1D2533, 0x1A2230), windowTitle = fill(0x151B27),
        windowRim = fill(0x3A475E), playerRim = across(0x35A5BE, 0x4C74C8, 0x7A45B4), rim = 1.2.dp, windowRadius = 9.dp, seam = color(0x3A475E),
        well = fill(0x0E1420), wellLit = color(0x1B2536), wellRim = fill(0x3A475E), wellRadius = 8.dp, listWell = fill(0x101724), listRim = across(0x35A5BE, 0x5A63C8, 0x8A3FC0), inputWell = fill(0x0F1521),
        text = color(0xF4F7FC), textSoft = color(0xD5DCE8), textDim = color(0x8E9BB0), symbol = color(0xA9B7CB), line = color(0x3A475E),
        accent = cyan, accentDeep = color(0x2189B4), signal = color(0xFF6F9F), signalText = color(0x0E1420), curve = color(0xA45BEB),
        scrollbar = color(0x43516A), picked = color(0x2D394B),
        keyRim = 1.2.dp, keyRadius = 7.dp,
        keys = mapOf(
            Role.PLAIN to (slate to lit),
            Role.SPEED to Face(color(0x121B28), text = cyan, rim = cyan, glow = cyan, textGlow = cyan).let { it to it },
            Role.CHIP to (hollow to lit), Role.WINDOW to (slate to lit),
            Role.TAB to (hollow to Face(color(0x26455C), color(0x6B2A5E), text = cyan, rim = color(0x5B7FA8), textGlow = cyan)),
            Role.KIND to (hollow to Face(color(0x1AAEDD), color(0x35DDF2), text = color(0x0E1420), rim = cyan, glow = cyan)),
            Role.ACCENT to Pair(
                Face(color(0x22B4E4), color(0x8A2BD0), text = color(0xFFFFFF), rim = color(0x6FA8F0), glow = color(0x4A7FE0), sideways = true),
                Face(color(0x1889B0), color(0x6A1FA2), text = color(0xFFFFFF), rim = color(0x6FA8F0), sideways = true),
            ),
        ),
        joined = setOf(Role.CHIP, Role.TAB, Role.KIND),
        transportHeight = 38.dp,
        display = DisplayLook(
            height = 88.dp, titleSize = 12.5f, time = cyan, timeGlow = cyan, unit = color(0x8E9BB0), artist = cyan, title = color(0xFFFFFF), titleGlow = color(0x2A8CA8), titleEnd = 56.dp, slots = color(0x1E2836),
            bars = listOf(cyan, color(0x3C8DF0)), highBars = listOf(color(0xB05CF5), color(0x7A45B4)), titleRim = across(0x3FE0F5, 0x5C86F0, 0xA13FE0),
        ),
        toggle = ToggleLook(fill(0x0A0E15), fill(0x0A0E15), color(0x43516A), color(0x4DC4FF), color(0x5A6880)),
        advPill = color(0x1B2332) to color(0x43516A),
        position = TrackLook(listOf(0f to color(0x2FE0F2), .5f to color(0x5F96F0), 1f to color(0x9A2FE0)), color(0x101622), 5.dp, color(0x3A475E), glow = color(0x5C86F0), orb = true, gripSize = 15.dp),
        volume = TrackLook(listOf(0f to color(0x3C8DF0), 1f to color(0x2FE0F2)), color(0x101622), 5.dp, color(0x3A475E), glow = color(0x2FA8E0)),
        gripTop = color(0xC4D0E0), gripBottom = color(0x7F91AB), tempoSymbol = Symbol.HEADPHONES,
        stickers = mapOf(
            Place.TITLE to listOf(
                Sticker(R.drawable.corner, Alignment.TopEnd, 21.dp, (-5).dp, 5.dp, mirrored = true, alpha = .7f), Sticker(R.drawable.corner, Alignment.BottomStart, 21.dp, 5.dp, (-5).dp, turn = 270f, alpha = .7f, idle = true),
                Sticker(R.drawable.chibi, Alignment.BottomEnd, 62.dp, (-4).dp, (-1).dp), Sticker(R.drawable.sparkle, Alignment.BottomEnd, 9.dp, (-70).dp, (-24).dp),
            ),
            Place.HINT to listOf(
                Sticker(R.drawable.corner, Alignment.TopEnd, 22.dp, (-6).dp, 6.dp, mirrored = true, alpha = .7f), Sticker(R.drawable.corner, Alignment.BottomStart, 22.dp, 6.dp, (-6).dp, turn = 270f, alpha = .7f),
                Sticker(R.drawable.chibi_wink, Alignment.BottomEnd, 74.dp, (-14).dp, (-1).dp), Sticker(R.drawable.sparkle, Alignment.BottomEnd, 9.dp, (-92).dp, (-46).dp),
            ),
        ),
    )
}

private val ACDC by lazy {
    val sand = color(0xDCCFB4)
    val yellow = color(0xFFD96A)
    val red = color(0xFF4A32)
    val metal = Face(color(0x47463F), color(0x31302C), text = sand, rim = color(0x100F0E), edge = color(0x6A675E), shade = color(0x1E1D1A))
    val hot = Face(color(0x2A0F0D), color(0x5C1712), text = yellow, symbol = yellow, rim = color(0x100F0E), textGlow = color(0xFF5A1F))
    Look(
        font = BARLOW, textScale = 1.12f,
        ground = fill(0x141412), groundTile = R.drawable.tile_metal, window = fill(0x2B2A27), windowTile = R.drawable.tile_metal, displayTile = R.drawable.tile_mesh,
        windowTitle = Brush.verticalGradient(listOf(color(0x7A776C).copy(alpha = 0.5f), color(0x3A3935).copy(alpha = 0.45f))), windowRim = down(0x77736A, 0x3A3731), rim = 1.4.dp, windowRadius = 6.dp, seam = color(0x0C0B0A), screws = true,
        well = down(0x1A0807, 0x2B0A08), wellLit = color(0x3A1512), wellRim = down(0x060505, 0x5B5850), wellRadius = 4.dp, listWell = fill(0x1B1A18), inputWell = down(0x171614, 0x23211F),
        text = sand, textSoft = sand, textDim = color(0xA59A83), symbol = sand, line = color(0x55524A),
        accent = yellow, accentDeep = color(0xA8261B), signal = color(0xFF7A3C), signalText = color(0x1A0807), curve = color(0xFF7A3C),
        scrollbar = color(0x6A675E), picked = color(0x4A2A22),
        keyRim = 1.4.dp, keyRadius = 4.dp, rivets = true, speedInset = true,
        keys = mapOf(
            Role.PLAIN to (metal to hot),
            Role.SPEED to Face(color(0x0F0E0D), color(0x181614), text = yellow, rim = color(0x080807), textGlow = color(0xFF6A1F)).let { it to it },
            Role.TAB to (Face(color(0x2E2D29), color(0x24231F), text = color(0xE0604F), rim = color(0x100F0E), edge = color(0x55524A)) to Face(color(0x55524C), color(0x3A3632), text = yellow, rim = color(0x100F0E), edge = color(0x8A867B), textGlow = red)),
            Role.KIND to (metal to Face(color(0x5A1410), color(0xC0201A), text = color(0xFFE7B0), rim = color(0x100F0E), glow = color(0xC0201A), textGlow = red)),
            Role.ACCENT to (Face(color(0x7E201C), color(0x561412), text = sand, rim = color(0x100F0E), edge = color(0xA9423A), shade = color(0x30100E)) to Face(color(0x40100E), text = yellow, rim = color(0x100F0E))),
            Role.CHIP to (metal to Face(color(0x14110F), text = yellow, rim = color(0x080807), textGlow = color(0xFF6A1F))),
            Role.WINDOW to (metal to hot),
        ),
        joined = setOf(Role.KIND), tabs = TabShape.FOLDER, folderGap = 3.dp,
        hintTile = R.drawable.tile_cloth, transportHeight = 40.dp,
        display = DisplayLook(
            height = 94.dp, time = color(0xFF6A4A), segments = true, timeGlow = color(0xFF2A14), centered = true, unit = color(0xE8785E), artist = color(0xFF6A50), title = yellow, titleGlow = red, titleCentered = true,
            detail = color(0xC08A6A), slots = null, bars = listOf(color(0xFF5A32), color(0xA8261B)), highBars = listOf(yellow, color(0xFF9A2E)), frame = true,
        ),
        toggle = ToggleLook(fill(0x0F0E0D), fill(0x0F0E0D), color(0x55524A), knob = R.drawable.knob_steel, lamp = color(0xFF4A24) to color(0x4A1510)),
        advPill = color(0x34332F) to color(0x67635A),
        position = TrackLook(listOf(0f to color(0xE01F1C), .5f to color(0xF56A22), 1f to color(0xFFD65A)), color(0x0E0D0C), 6.dp, color(0x080807), glow = color(0xFF3A1A), grip = R.drawable.grip_bolt, gripSize = 19.dp),
        volume = TrackLook(listOf(0f to color(0xE01F1C), 1f to color(0xFF6A3A)), color(0x0E0D0C), 5.dp, color(0x080807), glow = color(0xFF3A1A), grip = R.drawable.knob_steel, gripSize = 17.dp, ticks = color(0xB8402E)),
        tempo = TrackLook(listOf(0f to color(0xE01F1C), 1f to color(0xFFC04A)), color(0x0E0D0C), 5.dp, color(0x080807), glow = color(0xFF3A1A), grip = R.drawable.grip_pick, gripSize = 17.dp),
        slider = TrackLook(listOf(0f to color(0xE01F1C), 1f to color(0xFF6A3A)), color(0x0E0D0C), 5.dp, color(0x080807), glow = color(0xFF3A1A), grip = R.drawable.knob_steel, gripSize = 17.dp, ticks = color(0xB8402E)),
        gripTop = color(0xC9C5BA), gripBottom = color(0x6A675E), tempoSymbol = Symbol.GUITAR, emblem = R.drawable.speaker,
        stickers = mapOf(
            Place.TITLE to listOf(
                Sticker(R.drawable.bolt, Alignment.TopStart, 9.dp, 8.dp, 8.dp, mirrored = true, turn = 20f), Sticker(R.drawable.bolt, Alignment.TopEnd, 9.dp, (-8).dp, 8.dp, turn = 20f),
                Sticker(R.drawable.bolt, Alignment.BottomStart, 9.dp, 8.dp, (-8).dp, turn = 20f, idle = true), Sticker(R.drawable.bolt, Alignment.BottomEnd, 9.dp, (-8).dp, (-8).dp, mirrored = true, turn = 20f, idle = true),
            ),
            Place.HINT to listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomStart, Alignment.BottomEnd).map { at ->
                Sticker(R.drawable.screw, at, 9.dp, if (at == Alignment.TopStart || at == Alignment.BottomStart) 6.dp else (-6).dp, if (at == Alignment.TopStart || at == Alignment.TopEnd) 6.dp else (-6).dp)
            },
        ),
    )
}

private val KPOP by lazy {
    val black = color(0x141016)
    val mauve = color(0xA87FB8)
    val rose = color(0xC77C9E)
    val lime = color(0xE4F5A0)
    fun candy(top: Long, bottom: Long, text: Color = black, symbol: Color = mauve, rim: Long = 0xCBA3CF) =
        Face(color(top), color(bottom), text = text, symbol = symbol, rim = color(rim), edge = color(0xFFFFFF))
    val lilac = candy(0xF4ECFB, 0xDCCDF0)
    val pink = candy(0xFCE9EF, 0xF7CCDB, symbol = rose, rim = 0xE0A0B8)
    val lilacDown = Face(color(0xDDBBE2), color(0xEFCFE4), text = black, symbol = mauve, rim = color(0xCBA3CF))
    val pinkDown = Face(color(0xF7A9BF), color(0xFBC3D1), text = color(0xFFFFFF), symbol = rose, rim = color(0xD9849F), textGlow = color(0xD9849F))
    Look(
        light = true, font = ARCHIVO, textScale = 1.02f, bold = true,
        ground = diagonal(0xFFDDE2, 0xF3DDEB, 0xE4DDF0, 0xDCEAF8), window = diagonal(0xFDEDF1, 0xF6EAF4, 0xEFEEF8), windowTitle = across(0xFBE0E8, 0xF3E1EE, 0xEAE3F3),
        windowRim = fill(0xFFFFFF), rim = 1.4.dp, windowRadius = 10.dp, seam = color(0xE0BFD8), shadow = Color(0x33B07FB0),
        well = diagonal(0xFBD0DC, 0xE8C6E4, 0xCFC3EC, 0xCFE8EE), wellLit = color(0xF6D5E4), wellRim = fill(0xFFFFFF), wellRadius = 8.dp,
        listWell = diagonal(0xDDF1F0, 0xF3DCEB, 0xF1DFEE, 0xE3F1EE), inputWell = across(0xF7ECF4, 0xF4F4FB), inputRim = fill(0xD3A9CE), listRim = fill(0xFFFFFF),
        text = black, textSoft = black, textDim = color(0x6F5A78), symbol = mauve, line = color(0xD9BFDC),
        accent = color(0xB8336E), accentDeep = color(0xF7A9BF), signal = color(0xC02E62), signalText = color(0xFFFFFF), curve = color(0xE0608F),
        scrollbar = color(0xD9AFD4), picked = color(0xEFC6DC),
        keyRim = 1.2.dp, keyRadius = 7.dp, speedInset = true,
        keys = mapOf(
            Role.PLAIN to (lilac to lilacDown), Role.STEP to (candy(0xF4ECFB, 0xDCCDF0, text = mauve) to lilacDown),
            Role.PREVIOUS to (pink to pinkDown), Role.PLAY to (candy(0xE2F1FB, 0xDCCBF0, symbol = color(0x9A86C8)) to lilacDown), Role.PAUSE to (pink to pinkDown), Role.STOP to (pink to pinkDown),
            Role.SPEED to Face(color(0xD3A6D0), color(0xE0BBDB), text = color(0xEEFFAE), rim = color(0xF7E6F0), textGlow = color(0x9A5F9A)).let { it to it },
            Role.TAB to (pink to pinkDown), Role.KIND to (pink to pinkDown), Role.LAST_KIND to (lilac to pinkDown),
            Role.ACCENT to (Face(color(0xFBC3D0), color(0xF692AE), text = color(0xFFFFFF), rim = color(0xD9849F), edge = color(0xFFE6EC), textGlow = color(0xC8607F)) to pinkDown),
            Role.WINDOW to (pink to pinkDown),
        ),
        joined = setOf(Role.TRANSPORT, Role.PRESET, Role.TAB, Role.KIND),
        advToggle = ToggleLook(fill(0xB9E8AC), across(0xE4CBE4, 0xEEDCEE), color(0xD9A0BE), knob = R.drawable.heart_pink), transportHeight = 40.dp, inUse = R.drawable.heart_lime,
        display = DisplayLook(
            height = 86.dp, time = color(0xFFFFFF), segments = true, timeGlow = color(0xE58FB8), centered = true, unit = color(0xFFFFFF), artist = color(0xFFFFFF), title = lime, titleGlow = color(0xB77FB4), titleStart = 16.dp, titleEnd = 24.dp,
            detail = color(0x5E4A6C), slots = null, bars = listOf(color(0xFFFFFF), color(0xF7C6DA)), highBars = listOf(lime, color(0xFFFFFF)),
            titleWell = diagonal(0xF9C4D4, 0xDDB8E0, 0xCDBBEA, 0xF9DDD6),
        ),
        toggle = ToggleLook(across(0xF7A9BF, 0xFBC3D1), across(0xE4CBE4, 0xEEDCEE), color(0xD9A0BE), knob = R.drawable.heart_pink),
        position = TrackLook(listOf(0f to color(0xA9DDF3), .5f to color(0xD9B3EA), 1f to color(0xF9A9B8)), color(0xE5CEE3), 6.dp, color(0xC9A3CB), grip = R.drawable.grip_star, gripSize = 22.dp),
        volume = TrackLook(listOf(0f to color(0xA9DDF3), 1f to color(0xF9A3BC)), color(0xE5CEE3), 6.dp, color(0xC9A3CB), grip = R.drawable.heart_pink, gripSize = 21.dp),
        tempo = TrackLook(listOf(0f to color(0xA9DDF3), 1f to color(0xDDB0E8)), color(0xE5CEE3), 6.dp, color(0xC9A3CB), grip = R.drawable.heart_lilac, gripSize = 21.dp),
        gripTop = color(0xFFE1EA), gripBottom = color(0xF79DB8), tempoSymbol = Symbol.TACHO, emblem = R.drawable.cd,
        stickers = mapOf(
            Place.TIME to listOf(
                Sticker(R.drawable.heart_pink, Alignment.TopEnd, 10.dp, (-9).dp, 9.dp, turn = 12f), Sticker(R.drawable.sparkle, Alignment.TopEnd, 6.dp, (-22).dp, 7.dp), Sticker(R.drawable.sparkle, Alignment.TopEnd, 7.dp, (-7).dp, 22.dp),
                Sticker(R.drawable.heart_pink, Alignment.TopStart, 9.dp, 7.dp, 40.dp, turn = -10f), Sticker(R.drawable.sparkle, Alignment.TopStart, 6.dp, 6.dp, 30.dp),
            ),
            Place.TITLE to listOf(
                Sticker(R.drawable.sparkle, Alignment.TopEnd, 13.dp, (-11).dp, 8.dp), Sticker(R.drawable.sparkle, Alignment.TopEnd, 7.dp, (-6).dp, 22.dp),
                Sticker(R.drawable.sparkle, Alignment.BottomEnd, 15.dp, (-9).dp, (-10).dp), Sticker(R.drawable.sparkle, Alignment.BottomEnd, 7.dp, (-24).dp, (-7).dp, idle = true),
            ),
            Place.HINT to listOf(
                Sticker(R.drawable.sparkle, Alignment.TopStart, 15.dp, 9.dp, 9.dp), Sticker(R.drawable.sparkle, Alignment.TopStart, 8.dp, 24.dp, 6.dp), Sticker(R.drawable.sparkle, Alignment.TopStart, 6.dp, 7.dp, 28.dp), Sticker(R.drawable.sparkle, Alignment.BottomStart, 8.dp, 14.dp, (-10).dp),
                Sticker(R.drawable.sparkle, Alignment.TopEnd, 8.dp, (-14).dp, 10.dp), Sticker(R.drawable.sparkle, Alignment.BottomEnd, 16.dp, (-10).dp, (-14).dp), Sticker(R.drawable.sparkle, Alignment.BottomEnd, 8.dp, (-28).dp, (-9).dp),
            ),
        ),
    )
}

/** Das Aussehen zu einem Design. Jedes entsteht erst, wenn es zum ersten Mal gebraucht wird. */
fun lookOf(design: Design): Look = when (design) {
    Design.ORIGINAL -> ORIGINAL
    Design.KPOP -> KPOP
    Design.ACDC -> ACDC
    Design.ANIME -> ANIME
    Design.BELLO -> BELLO
    Design.BELLO_WINTER -> BELLO_WINTER
    Design.TIGER -> TIGER
}
