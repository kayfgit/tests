package io.github.kayfgit.blackboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/**
 * A slim slider for chalk thickness: a tapering track, and a thumb that is a dot of the current
 * chalk exactly as thick as it will draw. Drag (or tap) anywhere along it.
 */
@SuppressLint("ViewConstructor") // Only ever created in code.
class ThicknessView(context: Context, private val onChange: (Float) -> Unit) : View(context) {
    private val density = resources.displayMetrics.density
    private val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BACKGROUND }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TRACK }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        color = RING
    }
    private val bounds = RectF()
    private val wedge = Path()

    /** Half the chalk width, in dp. */
    var thickness: Float = Board.DEFAULT_THICKNESS
        set(value) {
            field = value.coerceIn(Board.MIN_THICKNESS, Board.MAX_THICKNESS)
            invalidate()
        }

    var color: Int = Chalk.colors.first()
        set(value) {
            field = value
            invalidate()
        }

    init {
        contentDescription = context.getString(R.string.thickness)
        isFocusable = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize((WIDTH_DP * density).toInt(), widthMeasureSpec),
            resolveSize((HEIGHT_DP * density).toInt(), heightMeasureSpec),
        )
    }

    private val trackStart get() = height / 2f
    private val trackEnd get() = width - height / 2f

    /** Screen x of the thumb for a thickness; thin values get more room (logarithmic). */
    fun xFor(value: Float): Float = trackStart + (trackEnd - trackStart) * fraction(value)

    fun valueAt(x: Float): Float {
        val t = ((x - trackStart) / (trackEnd - trackStart)).coerceIn(0f, 1f)
        return Board.MIN_THICKNESS * (Board.MAX_THICKNESS / Board.MIN_THICKNESS).pow(t)
    }

    private fun fraction(value: Float) =
        (ln(value / Board.MIN_THICKNESS) / ln(Board.MAX_THICKNESS / Board.MIN_THICKNESS)).coerceIn(0f, 1f)

    override fun onDraw(canvas: Canvas) {
        bounds.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(bounds, height / 2f, height / 2f, background)
        val cy = height / 2f
        val thin = THIN_DP * density / 2
        val thick = THICK_DP * density / 2
        wedge.rewind()
        wedge.moveTo(trackStart, cy - thin)
        wedge.lineTo(trackEnd, cy - thick)
        wedge.lineTo(trackEnd, cy + thick)
        wedge.lineTo(trackStart, cy + thin)
        wedge.close()
        canvas.drawPath(wedge, track)
        canvas.drawCircle(trackEnd, cy, thick, track)
        canvas.drawCircle(trackStart, cy, thin, track)
        val x = xFor(thickness)
        val radius = max(thickness * density, MIN_DOT_DP * density / 2)
        dot.color = color
        canvas.drawCircle(x, cy, radius, dot)
        canvas.drawCircle(x, cy, radius + ring.strokeWidth / 2, ring)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                set(valueAt(event.x))
            }
            MotionEvent.ACTION_UP -> performClick()
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private fun set(value: Float) {
        thickness = value
        onChange(thickness)
    }

    // Screen readers: an adjustable control that steps through the range.
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.SeekBar"
        val type = AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT
        info.rangeInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AccessibilityNodeInfo.RangeInfo(type, Board.MIN_THICKNESS, Board.MAX_THICKNESS, thickness)
        } else {
            @Suppress("DEPRECATION")
            AccessibilityNodeInfo.RangeInfo.obtain(type, Board.MIN_THICKNESS, Board.MAX_THICKNESS, thickness)
        }
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        val step = 1f / ACCESSIBILITY_STEPS
        return when (action) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> {
                set(valueAt(xFor(thickness) + step * (trackEnd - trackStart)))
                true
            }
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> {
                set(valueAt(xFor(thickness) - step * (trackEnd - trackStart)))
                true
            }
            else -> super.performAccessibilityAction(action, arguments)
        }
    }

    private companion object {
        const val WIDTH_DP = 240f
        const val HEIGHT_DP = 52f
        const val THIN_DP = 2f
        const val THICK_DP = 16f
        const val MIN_DOT_DP = 10f
        const val ACCESSIBILITY_STEPS = 10
        const val BACKGROUND = 0xCC1E1E1E.toInt()
        const val TRACK = 0x40FFFFFF
        const val RING = 0xFFFFFFFF.toInt()
    }
}
