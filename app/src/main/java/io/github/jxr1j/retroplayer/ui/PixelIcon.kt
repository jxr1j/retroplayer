package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor

/** Symbole, Punkt für Punkt gezeichnet. */
enum class Pixels(vararg val rows: String) {
    PLAY("##.......", "####.....", "######...", "########.", "#########", "########.", "######...", "####.....", "##......."),
    PAUSE("###...###", "###...###", "###...###", "###...###", "###...###", "###...###", "###...###", "###...###", "###...###"),
    NEXT("#......##", "###....##", "#####..##", "#########", "#####..##", "###....##", "#......##"),
    PREVIOUS("##......#", "##....###", "##..#####", "#########", "##..#####", "##....###", "##......#"),
    SHUFFLE(".........#.", "###...#####", "...#.#...#.", "....#......", "...#.#...#.", "###...#####", ".........#."),
    REPEAT("........#..", ".#########.", "#.......#..", "#..........", "..........#", "..#.......#", ".#########.", "..#........"),
    REPEAT_ONE("........#..", ".#########.", "#...##..#..", "#....#.....", ".....#....#", "..#..#....#", ".#########.", "..#........"),
    CLOSE("#.....#", "##...##", ".##.##.", "..###..", ".##.##.", "##...##", "#.....#"),
    MENU("##", "##", "..", "##", "##", "..", "##", "##"),
    OPEN("##...", ".##..", "..##.", "...##", "..##.", ".##..", "##..."),
    BACK("...##", "..##.", ".##..", "##...", ".##..", "..##.", "...##"),
    HANDLE("#########", ".........", "#########", ".........", "#########"),
    SEARCH(".####....", "#....#...", "#....#...", "#....#...", "#....#...", ".####....", "....##...", ".....##..", "......##."),
    FOLDER(".###.....", "#########", "#.......#", "#.......#", "#.......#", "#.......#", "#########"),
    NOTE("..######", "..######", "..#....#", "..#....#", "..#....#", ".##...##", "###..###", "##...##."),
    DISC("..####..", ".#....#.", "#......#", "#..##..#", "#..##..#", "#......#", ".#....#.", "..####.."),
    PERSON("..####..", "..####..", "..####..", "...##...", ".######.", "########", "########"),
}

@Composable
fun PixelIcon(icon: Pixels, modifier: Modifier = Modifier, size: Dp = 18.dp, color: Color = Retro.label) =
    Canvas(modifier.size(size)) {
        val columns = icon.rows.maxOf { it.length }
        // Ganze Gerätepixel, damit zwischen den Punkten keine Haarlinien entstehen.
        val dot = floor(minOf(this.size.width / columns, this.size.height / icon.rows.size)).coerceAtLeast(1f)
        val left = floor((this.size.width - dot * columns) / 2)
        val top = floor((this.size.height - dot * icon.rows.size) / 2)
        icon.rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, char -> if (char == '#') drawRect(color, Offset(left + x * dot, top + y * dot), Size(dot, dot)) }
        }
    }
