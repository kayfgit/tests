package io.github.kayfgit.blackboard

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import java.util.IdentityHashMap
import kotlin.math.max

/** Paints strokes and text onto a canvas for a given camera. */
class BoardRenderer {
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = TextStyle.paint()
    private val scratchPath = Path()

    /** Local-space paths of strokes and text outlines; items are immutable so these never go stale. */
    private val paths = IdentityHashMap<Item, Path>()

    /** Screen placements for the last camera, reused while the camera holds still (e.g. while drawing). */
    private val placements = IdentityHashMap<Item, Placement>()
    private var placedFor: Camera? = null
    private var placedIn: Viewport? = null

    /**
     * Draws [items], then the unfinished [current] stroke. [hidden] is skipped (text being edited).
     */
    fun draw(
        canvas: Canvas,
        items: List<Item>,
        camera: Camera,
        viewport: Viewport,
        current: Stroke?,
        hidden: Item? = null,
    ) {
        if (camera !== placedFor || viewport != placedIn) {
            placements.clear()
            placedFor = camera
            placedIn = viewport
        }
        // Forget the paths of undone or replaced items.
        if (paths.size > items.size) paths.keys.retainAll(items.toSet())
        for (item in items) {
            if (item === hidden) continue
            draw(canvas, item, placements.getOrPut(item) { Placement.of(item, camera, viewport) }, viewport)
        }
        if (current != null) draw(canvas, current, Placement.of(current, camera, viewport), viewport, cache = false)
    }

    private fun draw(canvas: Canvas, item: Item, placement: Placement, viewport: Viewport, cache: Boolean = true) {
        val visibility = StrokeLayout.classify(item, placement, viewport)
        if (visibility == Visibility.HIDDEN) return
        when (item) {
            is Stroke -> if (visibility == Visibility.FAST) {
                linePaint.color = item.color
                linePaint.strokeWidth = item.halfWidth * 2
                withPlacement(canvas, placement) {
                    canvas.drawPath(if (cache) paths.getOrPut(item) { pathOf(item) } else pathOf(item), linePaint)
                }
            } else {
                linePaint.color = item.color
                fillPaint.color = item.color
                for (shape in StrokeLayout.precise(item, placement, viewport)) drawShape(canvas, shape)
            }
            is TextItem -> if (visibility == Visibility.FAST) {
                textPaint.color = item.color
                textPaint.textSize = item.size
                withPlacement(canvas, placement) {
                    val ascent = -textPaint.fontMetrics.ascent
                    item.text.split('\n').forEachIndexed { i, line ->
                        canvas.drawText(line, 0f, ascent + i * textPaint.fontSpacing, textPaint)
                    }
                }
            } else {
                fillPaint.color = item.color
                val outline = paths.getOrPut(item) { outlineOf(item) }
                // Flatten curves finely enough for the magnification, within reason.
                val error = max(OUTLINE_PRECISION_PX / placement.ratio, MIN_OUTLINE_ERROR).toFloat()
                StrokeLayout.preciseOutlines(contoursOf(outline, error), placement, viewport)?.let {
                    drawShape(canvas, it)
                }
            }
        }
    }

    private inline fun withPlacement(canvas: Canvas, placement: Placement, block: () -> Unit) {
        canvas.save()
        canvas.translate(placement.x.toFloat(), placement.y.toFloat())
        canvas.rotate(Math.toDegrees(placement.rotation).toFloat())
        val ratio = placement.ratio.toFloat()
        canvas.scale(ratio, ratio)
        block()
        canvas.restore()
    }

    private fun drawShape(canvas: Canvas, shape: Shape) {
        when (shape) {
            is Shape.Line -> {
                linePaint.strokeWidth = shape.halfWidth * 2
                canvas.drawLine(shape.x0, shape.y0, shape.x1, shape.y1, linePaint)
            }
            is Shape.Dot -> canvas.drawCircle(shape.x, shape.y, shape.radius, fillPaint)
            is Shape.Polygon -> {
                scratchPath.rewind()
                addPolygon(scratchPath, shape.points)
                canvas.drawPath(scratchPath, fillPaint)
            }
            is Shape.Contours -> {
                scratchPath.rewind()
                scratchPath.fillType = Path.FillType.WINDING
                shape.contours.forEach { addPolygon(scratchPath, it) }
                canvas.drawPath(scratchPath, fillPaint)
            }
            Shape.FillScreen -> canvas.drawPaint(fillPaint)
        }
    }

    private fun addPolygon(path: Path, p: FloatArray) {
        path.moveTo(p[0], p[1])
        for (i in 2 until p.size step 2) path.lineTo(p[i], p[i + 1])
        path.close()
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

    /** Glyph outlines of a text item in its local units. */
    private fun outlineOf(item: TextItem): Path {
        textPaint.textSize = item.size
        val ascent = -textPaint.fontMetrics.ascent
        val outline = Path()
        item.text.split('\n').forEachIndexed { i, line ->
            val linePath = Path()
            textPaint.getTextPath(line, 0, line.length, 0f, ascent + i * textPaint.fontSpacing, linePath)
            outline.addPath(linePath)
        }
        return outline
    }

    /** Splits a flattened path into closed contours (x, y pairs). */
    private fun contoursOf(path: Path, error: Float): List<FloatArray> {
        val flat = path.approximate(error) // fraction, x, y; a repeated fraction starts a new contour
        val contours = ArrayList<FloatArray>()
        var current = ArrayList<Float>()
        for (i in flat.indices step 3) {
            if (i > 0 && flat[i] == flat[i - 3] && current.isNotEmpty()) {
                if (current.size >= 6) contours += current.toFloatArray()
                current = ArrayList()
            }
            current += flat[i + 1]
            current += flat[i + 2]
        }
        if (current.size >= 6) contours += current.toFloatArray()
        return contours
    }

    private companion object {
        const val DOT_LENGTH = 0.01f
        const val OUTLINE_PRECISION_PX = 0.35
        const val MIN_OUTLINE_ERROR = 0.002
    }
}
