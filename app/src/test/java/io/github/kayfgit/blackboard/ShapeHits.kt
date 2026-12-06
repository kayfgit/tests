package io.github.kayfgit.blackboard

/** Test helper: whether a screen point gets painted by a list of [Shape]s. */
internal fun List<Shape>.paints(x: Double, y: Double): Boolean = any { it.paints(x, y) }

internal fun Shape.paints(x: Double, y: Double): Boolean = when (this) {
    Shape.FillScreen -> true
    is Shape.Dot -> Math.hypot(x - this.x, y - this.y) <= radius
    is Shape.Line -> Geometry.distanceToSegment(x, y, x0.toDouble(), y0.toDouble(), x1.toDouble(), y1.toDouble()) <=
        halfWidth
    is Shape.Contours -> winding(contours, x, y) != 0
    is Shape.Polygon -> {
        // Even-odd ray casting.
        var inside = false
        val n = points.size / 2
        var j = n - 1
        for (i in 0 until n) {
            val xi = points[2 * i].toDouble()
            val yi = points[2 * i + 1].toDouble()
            val xj = points[2 * j].toDouble()
            val yj = points[2 * j + 1].toDouble()
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        inside
    }
}

/** Non-zero winding number of a point against closed contours (x, y pairs). */
internal fun winding(contours: List<FloatArray>, x: Double, y: Double): Int {
    var total = 0
    for (points in contours) {
        val n = points.size / 2
        for (i in 0 until n) {
            val x0 = points[2 * i].toDouble()
            val y0 = points[2 * i + 1].toDouble()
            val x1 = points[2 * ((i + 1) % n)].toDouble()
            val y1 = points[2 * ((i + 1) % n) + 1].toDouble()
            val side = (x1 - x0) * (y - y0) - (x - x0) * (y1 - y0)
            if (y0 <= y) {
                if (y1 > y && side > 0) total++
            } else if (y1 <= y && side < 0) {
                total--
            }
        }
    }
    return total
}
