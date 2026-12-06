package io.github.kayfgit.blackboard

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Printed capitals and digits drawn the way a finger draws them, for tests of the real model. */
object Handwriting {
    /** Strokes of each character in a box one unit tall (y down), and its width. */
    private val glyphs: Map<Char, Pair<Double, List<List<Pair<Double, Double>>>>> = mapOf(
        'A' to (0.64 to listOf(listOf(0.0 to 1.0, 0.32 to 0.0, 0.64 to 1.0), listOf(0.14 to 0.62, 0.5 to 0.62))),
        'E' to
            (0.55 to listOf(listOf(0.55 to 0.0, 0.0 to 0.0, 0.0 to 1.0, 0.55 to 1.0), listOf(0.0 to 0.5, 0.45 to 0.5))),
        'H' to
            (
                0.6 to
                    listOf(
                        listOf(0.0 to 0.0, 0.0 to 1.0),
                        listOf(0.6 to 0.0, 0.6 to 1.0),
                        listOf(0.0 to 0.5, 0.6 to 0.5),
                    )
                ),
        'L' to (0.5 to listOf(listOf(0.0 to 0.0, 0.0 to 1.0, 0.5 to 1.0))),
        'O' to (0.7 to listOf(ellipse(0.35, 0.5, 0.35, 0.5))),
        'T' to (0.6 to listOf(listOf(0.0 to 0.0, 0.6 to 0.0), listOf(0.3 to 0.0, 0.3 to 1.0))),
        '1' to (0.3 to listOf(listOf(0.05 to 0.18, 0.25 to 0.0, 0.25 to 1.0))),
        '4' to (0.6 to listOf(listOf(0.45 to 1.0, 0.45 to 0.0, 0.0 to 0.65, 0.6 to 0.65))),
        '7' to (0.6 to listOf(listOf(0.0 to 0.0, 0.6 to 0.0, 0.2 to 1.0))),
    )

    private fun ellipse(cx: Double, cy: Double, rx: Double, ry: Double) =
        (0..24).map { i -> (cx + rx * sin(2 * PI * i / 24)) to (cy - ry * cos(2 * PI * i / 24)) }

    /** [text] written from [x] on [baseline], capitals [size] tall; spaces are wide gaps. */
    fun write(text: String, x: Double = 50.0, baseline: Double = 300.0, size: Double = 120.0): List<DoubleArray> {
        val strokes = ArrayList<DoubleArray>()
        var left = x
        for (c in text) {
            if (c == ' ') {
                left += 0.7 * size
                continue
            }
            val (width, lines) = glyphs.getValue(c)
            for (line in lines) {
                strokes +=
                    line.flatMap { (u, v) -> listOf(left + u * size, baseline - size + v * size) }.toDoubleArray()
            }
            left += (width + 0.25) * size
        }
        return strokes
    }

    val samples = listOf("HELLO", "147", "TEA", "HOT TEA", "LATE").map { it to write(it) }
}
