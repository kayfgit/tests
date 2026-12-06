package io.github.kayfgit.blackboard

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Small double-precision geometry helpers, independent of Android. */
internal object Geometry {
    /** Distance from point P to segment AB. */
    fun distanceToSegment(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
        val dx = bx - ax
        val dy = by - ay
        val lengthSq = dx * dx + dy * dy
        val t = if (lengthSq == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / lengthSq).coerceIn(0.0, 1.0)
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }

    /** Distance from point P to the rectangle [left, right] x [top, bottom] (0 inside). */
    fun distanceToRect(px: Double, py: Double, left: Double, top: Double, right: Double, bottom: Double): Double {
        val dx = max(max(left - px, 0.0), px - right)
        val dy = max(max(top - py, 0.0), py - bottom)
        return hypot(dx, dy)
    }

    /**
     * Liang–Barsky: the part of segment AB inside the rectangle, as (x0, y0, x1, y1),
     * or null if the segment misses it.
     */
    fun clipSegment(
        ax: Double,
        ay: Double,
        bx: Double,
        by: Double,
        left: Double,
        top: Double,
        right: Double,
        bottom: Double,
    ): DoubleArray? {
        val dx = bx - ax
        val dy = by - ay
        var t0 = 0.0
        var t1 = 1.0
        val p = doubleArrayOf(-dx, dx, -dy, dy)
        val q = doubleArrayOf(ax - left, right - ax, ay - top, bottom - ay)
        for (i in 0 until 4) {
            if (p[i] == 0.0) {
                if (q[i] < 0) return null
            } else {
                val r = q[i] / p[i]
                if (p[i] < 0) t0 = max(t0, r) else t1 = min(t1, r)
                if (t0 > t1) return null
            }
        }
        return doubleArrayOf(ax + t0 * dx, ay + t0 * dy, ax + t1 * dx, ay + t1 * dy)
    }

    /**
     * Sutherland–Hodgman: the part of a convex polygon (x0, y0, x1, y1, ...) inside the rectangle.
     * Returns an empty array when nothing is left.
     */
    fun clipPolygon(polygon: DoubleArray, left: Double, top: Double, right: Double, bottom: Double): DoubleArray {
        var current = polygon
        for (edge in 0 until 4) {
            if (current.isEmpty()) break
            val out = ArrayList<Double>(current.size + 4)
            val n = current.size / 2
            for (i in 0 until n) {
                val ax = current[2 * i]
                val ay = current[2 * i + 1]
                val bx = current[2 * ((i + 1) % n)]
                val by = current[2 * ((i + 1) % n) + 1]
                val aIn = inside(edge, ax, ay, left, top, right, bottom)
                val bIn = inside(edge, bx, by, left, top, right, bottom)
                if (aIn) {
                    out += ax
                    out += ay
                }
                if (aIn != bIn) {
                    val t = when (edge) {
                        0 -> (left - ax) / (bx - ax)
                        1 -> (right - ax) / (bx - ax)
                        2 -> (top - ay) / (by - ay)
                        else -> (bottom - ay) / (by - ay)
                    }
                    out += ax + t * (bx - ax)
                    out += ay + t * (by - ay)
                }
            }
            current = out.toDoubleArray()
        }
        return if (current.size >= 6) current else DoubleArray(0)
    }

    private fun inside(edge: Int, x: Double, y: Double, l: Double, t: Double, r: Double, b: Double) = when (edge) {
        0 -> x >= l
        1 -> x <= r
        2 -> y >= t
        else -> y <= b
    }

    fun nearlyEqual(a: Double, b: Double, tolerance: Double) = abs(a - b) <= tolerance
}
