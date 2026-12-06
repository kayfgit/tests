package io.github.kayfgit.blackboard

/** Test helper: whether a screen point gets painted by a list of [Shape]s. */
internal fun List<Shape>.paints(x: Double, y: Double): Boolean = any { it.paints(x, y) }

internal fun Shape.paints(x: Double, y: Double): Boolean = when (this) {
    Shape.FillScreen -> true
    is Shape.Dot -> Math.hypot(x - this.x, y - this.y) <= radius
    is Shape.Line -> Geometry.distanceToSegment(x, y, x0.toDouble(), y0.toDouble(), x1.toDouble(), y1.toDouble()) <=
        halfWidth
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
