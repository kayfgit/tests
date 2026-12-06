package io.github.kayfgit.blackboard

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Where a stroke lands on screen: local point (lx, ly) maps to (x, y) + rotate * ratio * (lx, ly). */
data class Placement(val x: Double, val y: Double, val ratio: Double, val rotation: Double) {
    val cos: Double = cos(rotation)
    val sin: Double = sin(rotation)

    fun mapX(lx: Double, ly: Double) = x + ratio * (cos * lx - sin * ly)

    fun mapY(lx: Double, ly: Double) = y + ratio * (sin * lx + cos * ly)

    companion object {
        fun of(item: Item, camera: Camera, viewport: Viewport): Placement {
            val anchor = camera.worldToScreen(item.anchor, viewport)
            val ratio = BigMath.scalb(1.0, camera.zoomLog2 - item.zoomLog2)
            return Placement(anchor.x, anchor.y, ratio, camera.rotation + item.rotation)
        }
    }
}

/** How a stroke has to be drawn this frame. */
enum class Visibility {
    /** Off screen or smaller than a pixel. */
    HIDDEN,

    /** Near the screen: draw the cached path through the canvas matrix. */
    FAST,

    /** Magnified so much that floats would lose precision: draw clipped pieces computed in doubles. */
    PRECISE,
}

/** Something to paint, in screen pixels, produced by [StrokeLayout.precise]. */
sealed interface Shape {
    /** A round-capped line [halfWidth] thick on each side. */
    data class Line(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val halfWidth: Float) : Shape

    data class Dot(val x: Float, val y: Float, val radius: Float) : Shape

    /** A filled polygon, interleaved x, y. */
    class Polygon(val points: FloatArray) : Shape

    /** The whole screen is inside the stroke. */
    data object FillScreen : Shape

    /** Outlines filled together with the non-zero winding rule (so letters keep their holes). */
    class Contours(val contours: List<FloatArray>) : Shape
}

/**
 * Decides how strokes are drawn and, for extreme magnification, cuts them into pieces whose
 * coordinates stay close to the screen so that float rendering remains exact.
 */
object StrokeLayout {
    /** Strokes whose painted area is smaller than this radius (pixels) are skipped. */
    const val MIN_VISIBLE_RADIUS = 0.25

    /** Beyond this distance from the screen center (pixels) float paths lose sub-pixel precision. */
    const val FAST_LIMIT = 20_000.0

    fun classify(item: Item, placement: Placement, viewport: Viewport): Visibility {
        if (!placement.ratio.isFinite() || !placement.x.isFinite() || !placement.y.isFinite()) {
            return Visibility.HIDDEN
        }
        val radius = item.radius * placement.ratio
        if (radius < MIN_VISIBLE_RADIUS) return Visibility.HIDDEN
        val distance = Geometry.distanceToRect(
            placement.x,
            placement.y,
            0.0,
            0.0,
            viewport.width.toDouble(),
            viewport.height.toDouble(),
        )
        if (distance > radius) return Visibility.HIDDEN
        val farX = abs(placement.x - viewport.centerX) + radius
        val farY = abs(placement.y - viewport.centerY) + radius
        return if (farX < FAST_LIMIT && farY < FAST_LIMIT) Visibility.FAST else Visibility.PRECISE
    }

    /** The visible pieces of a stroke drawn in [Visibility.PRECISE] mode. */
    fun precise(stroke: Stroke, placement: Placement, viewport: Viewport): List<Shape> {
        val shapes = ArrayList<Shape>()
        val w = viewport.width.toDouble()
        val h = viewport.height.toDouble()
        val diagonal = hypot(w, h)
        val halfWidth = stroke.halfWidth * placement.ratio
        val huge = halfWidth > HUGE_FACTOR * diagonal
        val pts = stroke.points
        val n = stroke.pointCount

        fun px(i: Int) = placement.mapX(pts[2 * i].toDouble(), pts[2 * i + 1].toDouble())
        fun py(i: Int) = placement.mapY(pts[2 * i].toDouble(), pts[2 * i + 1].toDouble())

        for (i in 0 until n) {
            val ax = px(i)
            val ay = py(i)
            val last = i == n - 1
            val bx = if (last) ax else px(i + 1)
            val by = if (last) ay else py(i + 1)
            if (!last || n == 1) {
                val covered = if (huge) {
                    hugeSegment(ax, ay, bx, by, halfWidth, w, h, shapes)
                } else {
                    normalSegment(ax, ay, bx, by, halfWidth, w, h, shapes)
                    false
                }
                if (covered) return listOf(Shape.FillScreen)
            }
            // Every point of a very thick stroke is a round joint (or cap) far bigger than the screen.
            if (huge && cap(ax, ay, halfWidth, w, h, diagonal, shapes)) return listOf(Shape.FillScreen)
        }
        return shapes
    }

    /**
     * The visible part of hugely magnified text: each glyph outline (local x, y pairs) is mapped
     * to the screen in doubles and clipped to just around it, so floats stay precise.
     */
    fun preciseOutlines(contours: List<FloatArray>, placement: Placement, viewport: Viewport): Shape? {
        val w = viewport.width.toDouble()
        val h = viewport.height.toDouble()
        val clipped = contours.mapNotNull { local ->
            val screen = DoubleArray(local.size)
            for (i in local.indices step 2) {
                screen[i] = placement.mapX(local[i].toDouble(), local[i + 1].toDouble())
                screen[i + 1] = placement.mapY(local[i].toDouble(), local[i + 1].toDouble())
            }
            val inside = Geometry.clipPolygon(screen, -EDGE, -EDGE, w + EDGE, h + EDGE)
            if (inside.isEmpty()) null else FloatArray(inside.size) { inside[it].toFloat() }
        }
        return if (clipped.isEmpty()) null else Shape.Contours(clipped)
    }

    private fun normalSegment(
        ax: Double,
        ay: Double,
        bx: Double,
        by: Double,
        halfWidth: Double,
        w: Double,
        h: Double,
        out: MutableList<Shape>,
    ) {
        val margin = halfWidth + 1
        val clipped = Geometry.clipSegment(ax, ay, bx, by, -margin, -margin, w + margin, h + margin) ?: return
        val x0 = clipped[0].toFloat()
        val y0 = clipped[1].toFloat()
        val x1 = clipped[2].toFloat()
        val y1 = clipped[3].toFloat()
        if (x0 == x1 && y0 == y1) {
            out += Shape.Dot(x0, y0, halfWidth.toFloat())
        } else {
            out += Shape.Line(x0, y0, x1, y1, halfWidth.toFloat())
        }
    }

    /** The straight body of a very thick segment. Returns true if it covers the whole screen. */
    private fun hugeSegment(
        ax: Double,
        ay: Double,
        bx: Double,
        by: Double,
        halfWidth: Double,
        w: Double,
        h: Double,
        out: MutableList<Shape>,
    ): Boolean {
        val corners = arrayOf(0.0 to 0.0, w to 0.0, 0.0 to h, w to h)
        if (corners.all { (x, y) -> Geometry.distanceToSegment(x, y, ax, ay, bx, by) <= halfWidth }) return true
        val length = hypot(bx - ax, by - ay)
        if (length == 0.0) return false
        val nx = -(by - ay) / length * halfWidth
        val ny = (bx - ax) / length * halfWidth
        val quad = doubleArrayOf(ax + nx, ay + ny, bx + nx, by + ny, bx - nx, by - ny, ax - nx, ay - ny)
        val clipped = Geometry.clipPolygon(quad, -EDGE, -EDGE, w + EDGE, h + EDGE)
        if (clipped.isNotEmpty()) out += Shape.Polygon(FloatArray(clipped.size) { clipped[it].toFloat() })
        return false
    }

    /**
     * A round cap or joint of a very thick stroke: a disc far larger than the screen. Only the
     * slice of its edge near the screen is emitted, as a thin annular sector. Returns true if
     * the disc covers the whole screen.
     */
    private fun cap(
        cx: Double,
        cy: Double,
        radius: Double,
        w: Double,
        h: Double,
        diagonal: Double,
        out: MutableList<Shape>,
    ): Boolean {
        val mx = w / 2
        val my = h / 2
        val distance = hypot(mx - cx, my - cy)
        val halfDiagonal = diagonal / 2
        if (distance > radius + halfDiagonal + EDGE) return false
        if (distance < radius - halfDiagonal - EDGE) return true
        val toward = atan2(my - cy, mx - cx)
        val span = min(PI, asin(min(1.0, SPAN_FACTOR * diagonal / radius)))
        val inner = radius - DEPTH_FACTOR * diagonal
        val points = FloatArray(4 * ARC_STEPS)
        for (k in 0 until ARC_STEPS) {
            val angle = toward - span + 2 * span * k / (ARC_STEPS - 1)
            val c = cos(angle)
            val s = sin(angle)
            points[2 * k] = (cx + radius * c).toFloat()
            points[2 * k + 1] = (cy + radius * s).toFloat()
            val j = 2 * ARC_STEPS - 1 - k
            points[2 * j] = (cx + inner * c).toFloat()
            points[2 * j + 1] = (cy + inner * s).toFloat()
        }
        out += Shape.Polygon(points)
        return false
    }

    /** Thicker than this many screen diagonals, a stroke is built from polygons instead of lines. */
    private const val HUGE_FACTOR = 4.0
    private const val EDGE = 2.0
    private const val SPAN_FACTOR = 2.5
    private const val DEPTH_FACTOR = 3.0
    private const val ARC_STEPS = 96
}
