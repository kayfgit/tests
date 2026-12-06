package io.github.kayfgit.blackboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
import android.view.View

/** The infinite black board. One finger draws (or moves the board with the hand tool); two fingers pan, zoom and rotate. */
@SuppressLint("ViewConstructor") // Only ever created in code, with its board.
class BoardView(context: Context, val board: Board) : View(context) {
    val controller = BoardController(board).apply {
        halfWidth = CHALK_HALF_WIDTH_DP * resources.displayMetrics.density
        onChanged = {
            invalidate()
            onBoardChanged()
        }
    }

    /** Called after a touch changed the board (a stroke was added, the view moved, ...). */
    var onBoardChanged: () -> Unit = {}
    private val renderer = BoardRenderer()

    init {
        setBackgroundColor(Color.BLACK)
        contentDescription = context.getString(R.string.board_description)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        controller.viewport = Viewport(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        renderer.draw(canvas, board.strokes, board.camera, controller.viewport, controller.currentStroke)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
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
            MotionEvent.ACTION_POINTER_UP -> controller.pointerUp(event.getPointerId(event.actionIndex))
            MotionEvent.ACTION_UP -> {
                controller.pointerUp(event.getPointerId(event.actionIndex))
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> controller.cancel()
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private companion object {
        const val CHALK_HALF_WIDTH_DP = 2.5f
    }
}
