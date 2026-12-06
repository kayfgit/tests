package io.github.kayfgit.blackboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
import android.view.View

/**
 * The infinite black board. One finger draws (or moves the board with the hand tool, or writes with
 * the text tool); two fingers pan, zoom and rotate.
 */
@SuppressLint("ViewConstructor") // Only ever created in code, with its board.
class BoardView(context: Context, val board: Board) : View(context) {
    val controller = BoardController(board).apply {
        density = resources.displayMetrics.density
        onChanged = {
            invalidate()
            onBoardChanged()
        }
    }
    private val renderer = BoardRenderer()
    private var swallowing = false

    /** Called after a touch changed the board (a stroke was added, the view moved, ...). */
    var onBoardChanged: () -> Unit = {}

    /**
     * Asked when a finger first touches the board. Returning true swallows the whole touch, e.g.
     * when it only closes a popup.
     */
    var interceptTouch: () -> Boolean = { false }

    /**
     * Height (pixels) of the strip along the bottom edge where swiping up is the system's gesture
     * (reveal the navigation bar, go home). Touches starting there never draw: in full screen,
     * Android also hands that swipe to the app.
     */
    var systemGestureBottom: Int = (MIN_GESTURE_EDGE_DP * resources.displayMetrics.density).toInt()

    /** An item not to draw (the text being edited, shown by the editor instead). */
    var hiddenItem: Item? = null
        set(value) {
            field = value
            invalidate()
        }

    init {
        setBackgroundColor(Color.BLACK)
        contentDescription = context.getString(R.string.board_description)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        controller.viewport = Viewport(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        renderer.draw(canvas, board.items, board.camera, controller.viewport, controller.currentStroke, hiddenItem)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            swallowing = event.y >= height - systemGestureBottom || interceptTouch()
        }
        if (swallowing) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                swallowing = false
            }
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = event.actionIndex
                controller.pointerDown(
                    event.getPointerId(i),
                    event.getX(i).toDouble(),
                    event.getY(i).toDouble(),
                    event.eventTime,
                )
            }
            MotionEvent.ACTION_MOVE -> {
                // Replay the samples batched since the last frame, so fast strokes stay smooth.
                for (h in 0 until event.historySize) {
                    controller.pointersMoved(
                        (0 until event.pointerCount).associate {
                            event.getPointerId(it) to ScreenPoint(
                                event.getHistoricalX(it, h).toDouble(),
                                event.getHistoricalY(it, h).toDouble(),
                            )
                        },
                    )
                }
                controller.pointersMoved(
                    (0 until event.pointerCount).associate {
                        event.getPointerId(it) to ScreenPoint(event.getX(it).toDouble(), event.getY(it).toDouble())
                    },
                )
            }
            MotionEvent.ACTION_POINTER_UP -> controller.pointerUp(
                event.getPointerId(event.actionIndex),
                event.eventTime,
            )
            MotionEvent.ACTION_UP -> {
                controller.pointerUp(event.getPointerId(event.actionIndex), event.eventTime)
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> controller.cancel()
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    companion object {
        /** The bottom gesture strip is at least this tall, whatever the system reports. */
        const val MIN_GESTURE_EDGE_DP = 24f
    }
}
