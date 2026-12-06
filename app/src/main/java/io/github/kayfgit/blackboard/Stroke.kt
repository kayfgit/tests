package io.github.kayfgit.blackboard

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * One line of chalk.
 *
 * It is stored relative to an exact [anchor] (its first point) in "local" units: screen pixels at
 * the zoom it was drawn at ([zoomLog2]), with axes aligned to the board. Small float offsets
 * from an exact anchor keep strokes sharp at any depth of zoom.
 *
 * @property points local coordinates, interleaved as x0, y0, x1, y1, ...
 */
class Stroke(
    override val color: Int,
    override val anchor: WorldPoint,
    override val zoomLog2: Double,
    val halfWidth: Float,
    val points: FloatArray,
) : Item {
    /** Stroke points are stored along the board's own axes. */
    override val rotation: Double get() = 0.0

    init {
        require(points.size >= 2 && points.size % 2 == 0) { "A stroke needs at least one point" }
    }

    val pointCount: Int get() = points.size / 2

    override val radius: Float = run {
        var farthest = 0f
        for (i in points.indices step 2) farthest = max(farthest, hypot(points[i], points[i + 1]))
        farthest + halfWidth
    }
}

/** Collects screen-space touch samples into a [Stroke] for the camera they were drawn with. */
class StrokeBuilder(
    private val color: Int,
    private val camera: Camera,
    viewport: Viewport,
    private val halfWidth: Float,
    private val startX: Double,
    private val startY: Double,
) {
    private val anchor = camera.screenToWorld(startX, startY, viewport)
    private val cos = cos(-camera.rotation)
    private val sin = sin(-camera.rotation)
    private var points = FloatArray(64)
    private var size = 2
    private var lastX = startX
    private var lastY = startY

    /** Screen distance travelled from the first point, in pixels. */
    var travelled = 0.0
        private set

    /** Adds a sample; returns false if it was too close to the previous one to matter. */
    fun add(x: Double, y: Double): Boolean {
        val step = hypot(x - lastX, y - lastY)
        if (step < MIN_STEP) return false
        travelled += step
        lastX = x
        lastY = y
        if (size + 2 > points.size) points = points.copyOf(points.size * 2)
        val dx = x - startX
        val dy = y - startY
        points[size++] = (cos * dx - sin * dy).toFloat()
        points[size++] = (sin * dx + cos * dy).toFloat()
        return true
    }

    fun build(): Stroke = Stroke(color, anchor, camera.zoomLog2, halfWidth, points.copyOf(size))

    private companion object {
        const val MIN_STEP = 0.75
    }
}
