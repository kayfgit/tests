package io.github.kayfgit.blackboard

/**
 * Turns finger movements into drawing and camera changes, independent of Android's MotionEvent.
 *
 * - One finger draws with the current chalk, or moves the board when the hand tool is on.
 * - Two fingers pan, zoom and rotate the board together.
 * - A finger left on the board after a two-finger gesture never draws, until all fingers lift.
 */
class BoardController(private val board: Board) {
    var viewport: Viewport = Viewport(1, 1)

    /** Half the chalk width, in screen pixels. */
    var halfWidth: Float = 3f

    /** Called after anything visible changed. */
    var onChanged: () -> Unit = {}

    private enum class Mode { IDLE, DRAWING, PANNING, TRANSFORMING, WAITING_FOR_RELEASE }

    private var mode = Mode.IDLE
    private val pointers = LinkedHashMap<Int, ScreenPoint>()
    private var builder: StrokeBuilder? = null
    private var strokeStart = 0L

    /** The stroke being drawn right now, if any. */
    val currentStroke: Stroke? get() = builder?.build()

    val isDrawing: Boolean get() = mode == Mode.DRAWING

    fun pointerDown(id: Int, x: Double, y: Double, timeMs: Long) {
        pointers[id] = ScreenPoint(x, y)
        when (mode) {
            Mode.IDLE -> if (board.tool == Tool.PAN) {
                mode = Mode.PANNING
            } else {
                mode = Mode.DRAWING
                strokeStart = timeMs
                builder = StrokeBuilder(board.color, board.camera, viewport, halfWidth, x, y)
            }
            Mode.DRAWING -> {
                // A second finger means a gesture. A stroke that only just started was really the
                // gesture's first finger, so it is dropped; a longer one is kept.
                val stroke = builder
                if (stroke != null && (timeMs - strokeStart >= KEEP_AFTER_MS || stroke.travelled >= KEEP_AFTER_PX)) {
                    board.strokes += stroke.build()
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

    fun pointerUp(id: Int) {
        pointers.remove(id)
        when (mode) {
            Mode.DRAWING -> {
                builder?.let { board.strokes += it.build() }
                builder = null
                mode = Mode.IDLE
            }
            Mode.PANNING -> mode = Mode.IDLE
            Mode.TRANSFORMING -> if (pointers.size < 2) mode = Mode.WAITING_FOR_RELEASE
            Mode.IDLE, Mode.WAITING_FOR_RELEASE -> Unit
        }
        if (pointers.isEmpty()) mode = Mode.IDLE
        onChanged()
    }

    /** The system took the touch stream away (e.g. a system gesture): drop the unfinished stroke. */
    fun cancel() {
        pointers.clear()
        builder = null
        mode = Mode.IDLE
        onChanged()
    }

    companion object {
        /** A stroke older than this when a second finger lands is kept. */
        const val KEEP_AFTER_MS = 250L

        /** A stroke longer than this (pixels) when a second finger lands is kept. */
        const val KEEP_AFTER_PX = 48.0
    }
}
