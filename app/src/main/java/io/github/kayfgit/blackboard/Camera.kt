package io.github.kayfgit.blackboard

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log2
import kotlin.math.sin

/** An exact point on the infinite board. */
data class WorldPoint(val x: BigDecimal, val y: BigDecimal)

/** A point on the screen, in pixels. */
data class ScreenPoint(val x: Double, val y: Double)

/** The size of the drawing surface in pixels. */
data class Viewport(val width: Int, val height: Int) {
    val centerX: Double get() = width / 2.0
    val centerY: Double get() = height / 2.0
}

/**
 * Where the board is looked at from: the world point shown at the middle of the screen,
 * the zoom (as a power of two, so it is unbounded) and the rotation in radians.
 *
 * `screen = viewportCenter + rotate(rotation) * 2^zoomLog2 * (world - center)`
 */
data class Camera(
    val centerX: BigDecimal = BigDecimal.ZERO,
    val centerY: BigDecimal = BigDecimal.ZERO,
    val zoomLog2: Double = 0.0,
    val rotation: Double = 0.0,
) {
    fun screenToWorld(x: Double, y: Double, viewport: Viewport): WorldPoint {
        val dx = x - viewport.centerX
        val dy = y - viewport.centerY
        val c = cos(rotation)
        val s = sin(rotation)
        return WorldPoint(
            centerX + BigMath.scaledToBig(c * dx + s * dy, -zoomLog2),
            centerY + BigMath.scaledToBig(-s * dx + c * dy, -zoomLog2),
        )
    }

    fun worldToScreen(point: WorldPoint, viewport: Viewport): ScreenPoint {
        val ux = BigMath.scaledToDouble(point.x - centerX, zoomLog2)
        val uy = BigMath.scaledToDouble(point.y - centerY, zoomLog2)
        val c = cos(rotation)
        val s = sin(rotation)
        return ScreenPoint(viewport.centerX + c * ux - s * uy, viewport.centerY + s * ux + c * uy)
    }

    /** A camera that shows [world] at screen position ([x], [y]), keeping zoom and rotation. */
    fun withWorldPointAt(world: WorldPoint, x: Double, y: Double, viewport: Viewport): Camera {
        val dx = x - viewport.centerX
        val dy = y - viewport.centerY
        val c = cos(rotation)
        val s = sin(rotation)
        return copy(
            centerX = world.x - BigMath.scaledToBig(c * dx + s * dy, -zoomLog2),
            centerY = world.y - BigMath.scaledToBig(-s * dx + c * dy, -zoomLog2),
        ).normalized()
    }

    /**
     * The camera after two fingers moved from ([p1], [p2]) to ([q1], [q2]): the board pans, zooms
     * and rotates so that the points under the fingers stay under the fingers.
     */
    fun transformedBy(p1: ScreenPoint, p2: ScreenPoint, q1: ScreenPoint, q2: ScreenPoint, viewport: Viewport): Camera {
        val pivot = screenToWorld((p1.x + p2.x) / 2, (p1.y + p2.y) / 2, viewport)
        val before = hypot(p2.x - p1.x, p2.y - p1.y)
        val after = hypot(q2.x - q1.x, q2.y - q1.y)
        var zoom = zoomLog2
        var angle = rotation
        if (before > MIN_FINGER_SPAN && after > MIN_FINGER_SPAN) {
            zoom += log2(after / before)
            angle += atan2(q2.y - q1.y, q2.x - q1.x) - atan2(p2.y - p1.y, p2.x - p1.x)
        }
        return copy(zoomLog2 = zoom.coerceIn(-MAX_ZOOM_LOG2, MAX_ZOOM_LOG2), rotation = normalizeAngle(angle))
            .withWorldPointAt(pivot, (q1.x + q2.x) / 2, (q1.y + q2.y) / 2, viewport)
    }

    /** Drops digits finer than a billionth of a pixel so the numbers don't grow without need. */
    fun normalized(): Camera {
        val places = BigMath.decimalPlaces(zoomLog2)
        fun BigDecimal.trimmed() = if (scale() > places) setScale(places, RoundingMode.HALF_EVEN) else this
        return copy(centerX = centerX.trimmed(), centerY = centerY.trimmed())
    }

    companion object {
        /** Fingers closer than this (pixels) only pan: their angle and distance are too noisy. */
        const val MIN_FINGER_SPAN = 8.0

        /**
         * 2^±1,000,000: a safety bound, not a design limit. Reaching it takes hundreds of
         * thousands of pinches; it only keeps the exact arithmetic from overflowing an Int.
         */
        const val MAX_ZOOM_LOG2 = 1_000_000.0

        fun normalizeAngle(angle: Double): Double = Math.IEEEremainder(angle, 2 * PI)
    }
}
