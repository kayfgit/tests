package io.github.kayfgit.blackboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/** A small strip of chalk colors. Tap one to pick it up. */
@SuppressLint("ViewConstructor") // Only ever created in code.
class PaletteView(context: Context, val colors: List<Int>, selected: Int, private val onSelect: (Int) -> Unit) :
    View(context) {
    private val density = resources.displayMetrics.density
    private val swatch = SWATCH_DP * density
    private val gap = GAP_DP * density
    private val padding = PADDING_DP * density
    private val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BACKGROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = RING_DP * density
    }
    private val bounds = RectF()
    private var pressed = -1

    var selectedIndex: Int = colors.indexOf(selected).coerceAtLeast(0)
        private set

    init {
        contentDescription = context.getString(R.string.palette_description)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = colors.size * swatch + (colors.size - 1) * gap + 2 * padding
        val height = swatch + 2 * padding
        setMeasuredDimension(
            resolveSize(width.toInt(), widthMeasureSpec),
            resolveSize(height.toInt(), heightMeasureSpec),
        )
    }

    /** Center of swatch [index], in view coordinates. */
    fun swatchCenterX(index: Int): Float = padding + swatch / 2 + index * (swatch + gap)

    fun swatchCenterY(): Float = height / 2f

    /** The swatch under (x, y), or -1. Touches between swatches go to the nearest one. */
    fun indexAt(x: Float, y: Float): Int {
        if (x < 0 || y < 0 || x > width || y > height) return -1
        return ((x - padding + gap / 2) / (swatch + gap)).toInt().coerceIn(0, colors.lastIndex)
    }

    fun select(index: Int) {
        if (index !in colors.indices) return
        selectedIndex = index
        onSelect(colors[index])
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        bounds.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(bounds, height / 2f, height / 2f, background)
        val cy = swatchCenterY()
        val radius = swatch / 2 * DOT_SCALE
        colors.forEachIndexed { index, color ->
            val cx = swatchCenterX(index)
            fill.color = color
            canvas.drawCircle(cx, cy, radius, fill)
            if (color == BLACK) {
                ring.color = OUTLINE
                canvas.drawCircle(cx, cy, radius, ring)
            }
            if (index == selectedIndex) {
                ring.color = SELECTED
                canvas.drawCircle(cx, cy, swatch / 2, ring)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> pressed = indexAt(event.x, event.y)
            MotionEvent.ACTION_UP -> {
                val index = indexAt(event.x, event.y)
                if (index != -1 && index == pressed) {
                    select(index)
                    performClick()
                }
                pressed = -1
            }
            MotionEvent.ACTION_CANCEL -> pressed = -1
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private companion object {
        const val SWATCH_DP = 34f
        const val GAP_DP = 8f
        const val PADDING_DP = 8f
        const val RING_DP = 2f
        const val DOT_SCALE = 0.72f
        const val BACKGROUND = 0xCC1E1E1E.toInt()
        const val OUTLINE = 0xFF6E6E6E.toInt()
        const val SELECTED = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()
    }
}
