package com.sappa.sable.ui.keypad

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import com.sappa.sable.apps.AppRole
import kotlin.math.floor

/** A picture of 10 by 10 dots, drawn as text so that it can be read and changed here. */
@Immutable
class PixelIcon(vararg val rows: String) {
    init {
        require(rows.size == SIZE && rows.all { it.length == SIZE })
    }

    companion object {
        const val SIZE = 10
    }
}

@Composable
fun PixelGlyph(icon: PixelIcon, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Spacer(
        modifier.size(size).drawWithCache {
            // Whole pixels per dot, or some dots would come out wider than others.
            val dot = floor(this.size.minDimension / PixelIcon.SIZE).coerceAtLeast(1f)
            val start = floor((this.size.minDimension - dot * PixelIcon.SIZE) / 2)
            val path = Path()
            icon.rows.forEachIndexed { y, row ->
                row.forEachIndexed { x, char ->
                    if (char == '#') path.addRect(Rect(Offset(start + x * dot, start + y * dot), Size(dot, dot)))
                }
            }
            onDrawBehind { drawPath(path, color) }
        },
    )
}

object PixelIcons {
    val Phone = PixelIcon(
        "..........",
        ".##.......",
        "####......",
        "####......",
        ".##.......",
        ".###......",
        "..###.##..",
        "...######.",
        "....#####.",
        ".....###..",
    )
    val Letter = PixelIcon(
        "..........",
        ".########.",
        "##......##",
        "#.#....#.#",
        "#..#..#..#",
        "#...##...#",
        "#........#",
        "#........#",
        ".########.",
        "..........",
    )
    val Cross = PixelIcon(
        "..........",
        ".##....##.",
        ".###..###.",
        "..######..",
        "...####...",
        "...####...",
        "..######..",
        ".###..###.",
        ".##....##.",
        "..........",
    )
    private val Camera = PixelIcon(
        "..........",
        "...####...",
        ".########.",
        "#........#",
        "#...##...#",
        "#..#..#..#",
        "#..#..#..#",
        "#...##...#",
        "#........#",
        ".########.",
    )
    private val Globe = PixelIcon(
        "...####...",
        ".##.##.##.",
        ".#..##..#.",
        "#..#..#..#",
        "##########",
        "#..#..#..#",
        "#..#..#..#",
        ".#..##..#.",
        ".##.##.##.",
        "...####...",
    )
    private val At = PixelIcon(
        "..######..",
        ".#......#.",
        "#..###...#",
        "#.#..#...#",
        "#.#..#...#",
        "#.#..#..#.",
        "#..#####..",
        "#.........",
        ".#......#.",
        "..######..",
    )
    private val Calendar = PixelIcon(
        "..#....#..",
        "##########",
        "#........#",
        "##########",
        "#........#",
        "#.##.##..#",
        "#........#",
        "#.##.##..#",
        "#........#",
        "##########",
    )
    private val Picture = PixelIcon(
        "..........",
        "##########",
        "#........#",
        "#.##.....#",
        "#.##..#..#",
        "#....###.#",
        "#.#.######",
        "##########",
        "##########",
        "..........",
    )
    private val Pin = PixelIcon(
        "...####...",
        "..#....#..",
        ".#..##..#.",
        ".#..##..#.",
        ".#......#.",
        "..#....#..",
        "..#....#..",
        "...#..#...",
        "....##....",
        "..........",
    )
    private val Note = PixelIcon(
        "....#####.",
        "....#...#.",
        "....#####.",
        "....#...#.",
        "....#...#.",
        "....#...#.",
        "..###.###.",
        ".####.###.",
        ".####.....",
        "..##......",
    )
    private val Person = PixelIcon(
        "...####...",
        "..######..",
        "..######..",
        "..######..",
        "...####...",
        "..........",
        "..######..",
        ".########.",
        "##########",
        "##########",
    )
    private val Clock = PixelIcon(
        "...####...",
        "..#....#..",
        ".#..#...#.",
        "#...#....#",
        "#...#....#",
        "#...###..#",
        "#........#",
        ".#......#.",
        "..#....#..",
        "...####...",
    )
    private val Sums = PixelIcon(
        "#########.",
        "#.......#.",
        "#.#####.#.",
        "#.......#.",
        "#.#.#.#.#.",
        "#.......#.",
        "#.#.#.#.#.",
        "#.......#.",
        "#########.",
        "..........",
    )
    private val Cog = PixelIcon(
        "....##....",
        ".#.####.#.",
        "..######..",
        ".###..###.",
        "###....###",
        "###....###",
        ".###..###.",
        "..######..",
        ".#.####.#.",
        "....##....",
    )

    fun of(role: AppRole): PixelIcon = when (role) {
        AppRole.PHONE -> Phone
        AppRole.MESSAGES -> Letter
        AppRole.CAMERA -> Camera
        AppRole.BROWSER -> Globe
        AppRole.MAIL -> At
        AppRole.CALENDAR -> Calendar
        AppRole.GALLERY -> Picture
        AppRole.MAPS -> Pin
        AppRole.MUSIC -> Note
        AppRole.CONTACTS -> Person
        AppRole.CLOCK -> Clock
        AppRole.CALCULATOR -> Sums
        AppRole.SETTINGS -> Cog
    }
}
