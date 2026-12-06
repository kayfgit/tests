package io.github.kayfgit.blackboard

import android.view.MotionEvent
import android.view.View

/** Test helper that sends realistic multi-touch MotionEvents to a view. */
internal class Touch(private val view: View) {
    private val fingers = LinkedHashMap<Int, Pair<Float, Float>>()
    private var downTime = 0L
    var time = 0L

    fun down(id: Int, x: Float, y: Float) {
        fingers[id] = x to y
        val action = if (fingers.size == 1) {
            downTime = time
            MotionEvent.ACTION_DOWN
        } else {
            MotionEvent.ACTION_POINTER_DOWN or (fingers.keys.indexOf(id) shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        }
        send(action)
    }

    fun move(vararg moves: Pair<Int, Pair<Float, Float>>) {
        time += 16
        for ((id, at) in moves) fingers[id] = at
        send(MotionEvent.ACTION_MOVE)
    }

    fun up(id: Int) {
        time += 16
        val action = if (fingers.size == 1) {
            MotionEvent.ACTION_UP
        } else {
            MotionEvent.ACTION_POINTER_UP or (fingers.keys.indexOf(id) shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        }
        send(action)
        fingers.remove(id)
    }

    /** A one-finger line through the given points. */
    fun stroke(vararg points: Pair<Float, Float>) {
        down(0, points[0].first, points[0].second)
        for (point in points.drop(1)) move(0 to point)
        up(0)
        time += 1000
    }

    /** Two fingers moving from (a1, a2) to (b1, b2) in [steps] steps. */
    fun twoFingers(
        a1: Pair<Float, Float>,
        a2: Pair<Float, Float>,
        b1: Pair<Float, Float>,
        b2: Pair<Float, Float>,
        steps: Int = 10,
    ) {
        down(0, a1.first, a1.second)
        down(1, a2.first, a2.second)
        for (i in 1..steps) {
            val t = i / steps.toFloat()
            move(0 to lerp(a1, b1, t), 1 to lerp(a2, b2, t))
        }
        up(1)
        up(0)
        time += 1000
    }

    private fun lerp(a: Pair<Float, Float>, b: Pair<Float, Float>, t: Float) =
        (a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t)

    private fun send(action: Int) {
        val ids = fingers.keys.toList()
        val properties = Array(ids.size) { i ->
            MotionEvent.PointerProperties().apply {
                id = ids[i]
                toolType =
                    MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coords = Array(ids.size) { i ->
            MotionEvent.PointerCoords().apply {
                x = fingers.getValue(ids[i]).first
                y = fingers.getValue(ids[i]).second
                pressure = 1f
                size = 1f
            }
        }
        val event = MotionEvent.obtain(downTime, time, action, ids.size, properties, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
        view.dispatchTouchEvent(event)
        event.recycle()
    }
}
