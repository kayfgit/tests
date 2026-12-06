package io.github.kayfgit.blackboard

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import java.util.IdentityHashMap

/** Paints strokes onto a canvas for a given camera. */
class BoardRenderer {
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val polygonPath = Path()

    /** Local-space paths of finished strokes; strokes are immutable so these never go stale. */
    private val paths = IdentityHashMap<Stroke, Path>()

    /** Screen placements for the last camera, reused while the camera holds still (e.g. while drawing). */
    private val placements = IdentityHashMap<Stroke, Placement>()
    private var placedFor: Camera? = null
    private var placedIn: Viewport? = null

    fun draw(canvas: Canvas, strokes: List<Stroke>, camera: Camera, viewport: Viewport, current: Stroke?) {
        if (camera !== placedFor || viewport != placedIn) {
            placements.clear()
            placedFor = camera
            placedIn = viewport
        }
        // Forget the paths of undone strokes.
        if (paths.size > strokes.size) paths.keys.retainAll(strokes.toSet())
        for (stroke in strokes) {
            val placement = placements.getOrPut(stroke) { Placement.of(stroke, camera, viewport) }
            draw(canvas, stroke, placement, viewport, paths.getOrPut(stroke) { pathOf(stroke) })
        }
        if (current != null) draw(canvas, current, Placement.of(current, camera, viewport), viewport, pathOf(current))
    }

    private fun draw(canvas: Canvas, stroke: Stroke, placement: Placement, viewport: Viewport, path: Path) {
        when (StrokeLayout.classify(stroke, placement, viewport)) {
            Visibility.HIDDEN -> Unit
            Visibility.FAST -> {
                linePaint.color = stroke.color
                linePaint.strokeWidth = stroke.halfWidth * 2
                canvas.save()
                canvas.translate(placement.x.toFloat(), placement.y.toFloat())
                canvas.rotate(Math.toDegrees(placement.rotation).toFloat())
                val ratio = placement.ratio.toFloat()
                canvas.scale(ratio, ratio)
                canvas.drawPath(path, linePaint)
                canvas.restore()
            }
            Visibility.PRECISE -> {
                linePaint.color = stroke.color
                fillPaint.color = stroke.color
                for (shape in StrokeLayout.precise(stroke, placement, viewport)) drawShape(canvas, shape)
            }
        }
    }

    private fun drawShape(canvas: Canvas, shape: Shape) {
        when (shape) {
            is Shape.Line -> {
                linePaint.strokeWidth = shape.halfWidth * 2
                canvas.drawLine(shape.x0, shape.y0, shape.x1, shape.y1, linePaint)
            }
            is Shape.Dot -> canvas.drawCircle(shape.x, shape.y, shape.radius, fillPaint)
            is Shape.Polygon -> {
                polygonPath.rewind()
                val p = shape.points
                polygonPath.moveTo(p[0], p[1])
                for (i in 2 until p.size step 2) polygonPath.lineTo(p[i], p[i + 1])
                polygonPath.close()
                canvas.drawPath(polygonPath, fillPaint)
            }
            Shape.FillScreen -> canvas.drawPaint(fillPaint)
        }
    }

    private fun pathOf(stroke: Stroke): Path = Path().apply {
        val p = stroke.points
        moveTo(p[0], p[1])
        if (stroke.pointCount == 1) {
            // A tap: a tiny segment so the round caps paint a dot.
            lineTo(p[0] + DOT_LENGTH, p[1])
        } else {
            for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1])
        }
    }

    private companion object {
        const val DOT_LENGTH = 0.01f
    }
}
