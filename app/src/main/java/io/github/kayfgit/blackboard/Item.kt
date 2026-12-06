package io.github.kayfgit.blackboard

import kotlin.math.hypot

/**
 * Something on the board. Each item sits at an exact [anchor] and keeps its own geometry in
 * small "local" units: screen pixels at the zoom it was made at ([zoomLog2]), with local axes
 * turned by [rotation] radians from the board's axes.
 */
sealed interface Item {
    val color: Int
    val anchor: WorldPoint
    val zoomLog2: Double
    val rotation: Double

    /** Distance from the anchor to the farthest painted pixel, in local units. */
    val radius: Float
}

/**
 * Typed (or recognized) text. [anchor] is the top-left corner of the text box; local x runs along
 * the line. [size] is the font size and [width]/[height] the measured box, all in local units.
 */
class TextItem(
    override val color: Int,
    override val anchor: WorldPoint,
    override val zoomLog2: Double,
    override val rotation: Double,
    val size: Float,
    val text: String,
    val width: Float,
    val height: Float,
) : Item {
    override val radius: Float = hypot(width, height)

    /** Whether local point ([x], [y]) is on the text box, give or take [slop] local units. */
    fun contains(x: Double, y: Double, slop: Double = 0.0): Boolean =
        x >= -slop && y >= -slop && x <= width + slop && y <= height + slop

    fun withText(text: String, width: Float, height: Float) =
        TextItem(color, anchor, zoomLog2, rotation, size, text, width, height)
}
