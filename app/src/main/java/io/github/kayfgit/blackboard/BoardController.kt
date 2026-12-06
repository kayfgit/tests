package io.github.kayfgit.blackboard

import kotlin.math.max
import kotlin.math.min

/**
 * Turns finger movements into drawing and camera changes, independent of Android's MotionEvent.
 *
 * - One finger draws with the current chalk, moves the board with the hand tool, or with the
 *   text tool writes by hand (a tap away from fresh writing asks for typing instead).
 * - Two fingers pan, zoom and rotate the board together.
 * - A finger left on the board after a two-finger gesture never draws, until all fingers lift.
 */
class BoardController(private val board: Board) {
    var viewport: Viewport = Viewport(1, 1)

    /** Screen pixels per dp; chalk thickness is kept in dp. */
    var density: Float = 1f

    /** Half the chalk width, in screen pixels. */
    val halfWidth: Float get() = board.thickness * density

    /** Called after anything visible changed. */
    var onChanged: () -> Unit = {}

    /** A finger touched the board (used to pause handwriting recognition). */
    var onTouchStarted: () -> Unit = {}

    /** The last finger left the board, or the system took the touch away. */
    var onTouchEnded: () -> Unit = {}

    /** With the text tool: a tap at this screen point, away from fresh handwriting. */
    var onTextTap: (x: Double, y: Double) -> Unit = { _, _ -> }

    /** With the text tool: a handwritten stroke was finished. */
    var onHandwriting: () -> Unit = {}

    private enum class Mode { IDLE, DRAWING, PANNING, TRANSFORMING, WAITING_FOR_RELEASE }

    private var mode = Mode.IDLE
    private val pointers = LinkedHashMap<Int, ScreenPoint>()
    private var builder: StrokeBuilder? = null
    private var strokeStart = 0L
    private var startPoint = ScreenPoint(0.0, 0.0)
    private val handwriting = ArrayList<Stroke>()

    /** The stroke being drawn right now, if any. */
    val currentStroke: Stroke? get() = builder?.build()

    val isDrawing: Boolean get() = mode == Mode.DRAWING

    /** Whether any finger is on the board. */
    val isTouched: Boolean get() = pointers.isNotEmpty()

    /** Handwritten strokes waiting to be read, still on the board, oldest first. */
    val pendingHandwriting: List<Stroke> get() = handwriting.filter { stroke -> board.items.any { it === stroke } }

    /** Hands over the waiting handwriting and forgets it. */
    fun takeHandwriting(): List<Stroke> = pendingHandwriting.also { handwriting.clear() }

    fun pointerDown(id: Int, x: Double, y: Double, timeMs: Long) {
        pointers[id] = ScreenPoint(x, y)
        if (pointers.size == 1) onTouchStarted()
        when (mode) {
            Mode.IDLE -> if (board.tool == Tool.PAN) {
                mode = Mode.PANNING
            } else {
                mode = Mode.DRAWING
                strokeStart = timeMs
                startPoint = ScreenPoint(x, y)
                builder = StrokeBuilder(board.color, board.camera, viewport, halfWidth, x, y)
            }
            Mode.DRAWING -> {
                // A second finger means a gesture. A stroke that only just started was really the
                // gesture's first finger, so it is dropped; a longer one is kept.
                val stroke = builder
                if (stroke != null && (timeMs - strokeStart >= KEEP_AFTER_MS || stroke.travelled >= KEEP_AFTER_PX)) {
                    commit(stroke.build())
                }
                builder = null
                mode = Mode.TRANSFORMING
            }
            Mode.PANNING -> mode = Mode.TRANSFORMING
            Mode.WAITING_FOR_RELEASE -> if (pointers.size >= 2) mode = Mode.TRANSFORMING
            Mode.TRANSFORMING -> Unit
        }
        onChanged()
    }

    /** All pointers that moved in one batch, as id to new position. */
    fun pointersMoved(moves: Map<Int, ScreenPoint>) {
        when (mode) {
            Mode.DRAWING -> {
                val id = pointers.keys.first()
                val to = moves[id] ?: return
                pointers[id] = to
                if (builder?.add(to.x, to.y) == true) onChanged()
            }
            Mode.PANNING -> {
                val id = pointers.keys.first()
                val from = pointers.getValue(id)
                val to = moves[id] ?: return
                pointers[id] = to
                if (from != to) {
                    // Keep the point that was under the finger under it.
                    val grabbed = board.camera.screenToWorld(from.x, from.y, viewport)
                    board.camera = board.camera.withWorldPointAt(grabbed, to.x, to.y, viewport)
                    onChanged()
                }
            }
            Mode.TRANSFORMING -> {
                val ids = pointers.keys.take(2)
                val p1 = pointers.getValue(ids[0])
                val p2 = pointers.getValue(ids[1])
                for ((id, point) in moves) if (id in pointers) pointers[id] = point
                val q1 = pointers.getValue(ids[0])
                val q2 = pointers.getValue(ids[1])
                if (p1 != q1 || p2 != q2) {
                    board.camera = board.camera.transformedBy(p1, p2, q1, q2, viewport)
                    onChanged()
                }
            }
            Mode.IDLE, Mode.WAITING_FOR_RELEASE -> {
                for ((id, point) in moves) if (id in pointers) pointers[id] = point
            }
        }
    }

    fun pointerUp(id: Int, timeMs: Long = strokeStart) {
        pointers.remove(id)
        when (mode) {
            Mode.DRAWING -> {
                builder?.let { finish(it, timeMs) }
                builder = null
                mode = Mode.IDLE
            }
            Mode.PANNING -> mode = Mode.IDLE
            Mode.TRANSFORMING -> if (pointers.size < 2) mode = Mode.WAITING_FOR_RELEASE
            Mode.IDLE, Mode.WAITING_FOR_RELEASE -> Unit
        }
        if (pointers.isEmpty()) mode = Mode.IDLE
        onChanged()
        if (pointers.isEmpty()) onTouchEnded()
    }

    /** The system took the touch stream away (e.g. a system gesture): drop the unfinished stroke. */
    fun cancel() {
        pointers.clear()
        builder = null
        mode = Mode.IDLE
        onChanged()
        onTouchEnded()
    }

    private fun finish(builder: StrokeBuilder, timeMs: Long) {
        val stroke = builder.build()
        if (board.tool != Tool.TEXT) {
            commit(stroke)
            return
        }
        val tap = builder.travelled < TAP_SLOP_DP * density && timeMs - strokeStart < TAP_MS
        if (tap && !nearHandwriting(startPoint)) {
            onTextTap(startPoint.x, startPoint.y)
        } else {
            commit(stroke) // a real stroke, or the dot of an i / a full stop
        }
    }

    private fun commit(stroke: Stroke) {
        board.add(stroke)
        if (board.tool == Tool.TEXT) {
            handwriting += stroke
            onHandwriting()
        }
    }

    /** Whether a screen point is on or next to the handwriting waiting to be read. */
    private fun nearHandwriting(point: ScreenPoint): Boolean {
        val strokes = pendingHandwriting
        if (strokes.isEmpty()) return false
        var left = Double.MAX_VALUE
        var top = Double.MAX_VALUE
        var right = -Double.MAX_VALUE
        var bottom = -Double.MAX_VALUE
        for (stroke in strokes) {
            val placement = Placement.of(stroke, board.camera, viewport)
            for (i in 0 until stroke.pointCount) {
                val x = placement.mapX(stroke.points[2 * i].toDouble(), stroke.points[2 * i + 1].toDouble())
                val y = placement.mapY(stroke.points[2 * i].toDouble(), stroke.points[2 * i + 1].toDouble())
                left = min(left, x)
                right = max(right, x)
                top = min(top, y)
                bottom = max(bottom, y)
            }
        }
        val margin =
            max(bottom - top, right - left).coerceAtMost(bottom - top + MARGIN_DP * density) * 0.6 + MARGIN_DP * density
        return point.x in left - margin..right + margin && point.y in top - margin..bottom + margin
    }

    companion object {
        /** A stroke older than this when a second finger lands is kept. */
        const val KEEP_AFTER_MS = 250L

        /** A stroke longer than this (pixels) when a second finger lands is kept. */
        const val KEEP_AFTER_PX = 48.0

        /** With the text tool, a touch moving less than this (dp) and lifting quickly is a tap. */
        const val TAP_SLOP_DP = 10.0
        const val TAP_MS = 300L
        private const val MARGIN_DP = 24.0
    }
}
