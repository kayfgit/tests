package io.github.kayfgit.blackboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import kotlin.math.hypot

/**
 * Holds the buttons over the board and makes them easy to hit: a touch that lands just off a
 * button (in a gap of the toolbar, on its edge, beside the home button) goes to the nearest one
 * within [slop] instead of drawing a dot on the board. Touches farther from every button fall
 * through to the board.
 */
@SuppressLint("ViewConstructor")
class ControlsLayout(
    context: Context,
    /** False while a finger is already on the board: a second finger is part of a pinch, not a tap. */
    private val canHelp: () -> Boolean = { true },
    private val targets: () -> List<View>,
) : LinearLayout(context) {
    /** How far (pixels) around a button still counts as hitting it. */
    var slop = SLOP_DP * resources.displayMetrics.density

    private var routed: View? = null
    private var shiftX = 0f
    private var shiftY = 0f
    private val rect = Rect()

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            routed = null
            val hit = if (canHelp()) nearest(event.x, event.y) else null
            // A touch on a button is the button's own; only touches just off one are moved onto it.
            if (hit != null && !hit.second.contains(event.x.toInt(), event.y.toInt())) {
                val (view, box) = hit
                // Move the touch just inside the button, and keep that shift for the whole gesture.
                val inset = minOf(box.width(), box.height()) * EDGE_INSET
                shiftX = event.x.coerceIn(box.left + inset, box.right - inset) - event.x
                shiftY = event.y.coerceIn(box.top + inset, box.bottom - inset) - event.y
                routed = view
            }
        }
        val target = routed ?: return super.dispatchTouchEvent(event)
        offsetDescendantRectToMyCoords(target, rect.apply { set(0, 0, 0, 0) })
        val copy = MotionEvent.obtain(event)
        copy.offsetLocation(shiftX - rect.left, shiftY - rect.top)
        target.dispatchTouchEvent(copy)
        copy.recycle()
        if (event.actionMasked == MotionEvent.ACTION_UP ||
            event.actionMasked == MotionEvent.ACTION_CANCEL
        ) {
            routed = null
        }
        return true
    }

    /** The shown button closest to ([x], [y]) within [slop], with its box in this view's coordinates. */
    private fun nearest(x: Float, y: Float): Pair<View, Rect>? {
        var best: Pair<View, Rect>? = null
        var bestDistance = Float.MAX_VALUE
        for (view in targets()) {
            if (!view.isShown || view.width == 0) continue
            val box = Rect(0, 0, view.width, view.height)
            offsetDescendantRectToMyCoords(view, box)
            val dx = maxOf(box.left - x, 0f, x - box.right)
            val dy = maxOf(box.top - y, 0f, y - box.bottom)
            val distance = hypot(dx, dy)
            if (distance <= slop && distance < bestDistance) {
                best = view to box
                bestDistance = distance
            }
        }
        return best
    }

    private companion object {
        const val SLOP_DP = 14f

        /** A touch moved onto a button lands this fraction of its size inside the edge. */
        const val EDGE_INSET = 0.2f
    }
}
