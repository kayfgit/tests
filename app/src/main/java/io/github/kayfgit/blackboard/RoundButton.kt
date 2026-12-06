package io.github.kayfgit.blackboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.min

/**
 * A round toolbar button showing either an [icon] or a chalk [swatch]. Selection shows as a
 * ring (swatches) or a lit background (icons); disabled buttons are dimmed. Being a plain
 * clickable View, it gets click handling, focus and screen-reader support from the platform.
 */
@SuppressLint("ViewConstructor") // Only ever created in code.
class RoundButton(
    context: Context,
    icon: Drawable? = null,
    val swatch: Int? = null,
    description: CharSequence,
    private val floating: Boolean = false,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = RING_DP * density
    }

    /** For the selected swatch: chalk thickness as 0..1, shown as a small dot in its middle. */
    var thicknessHint: Float = 0.3f
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var icon: Drawable? = icon?.mutate()
        set(value) {
            field = value?.mutate()
            invalidate()
        }

    init {
        isClickable = true
        isFocusable = true
        contentDescription = description
        val ripple = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless))
        background = ripple.getDrawable(0)
        ripple.recycle() // TypedArray is only AutoCloseable from Android 12.
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = (FLOATING_SIZE_DP * density).toInt()
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) / 2f
        if (floating) {
            fill.color = FLOATING_BACKGROUND
            canvas.drawCircle(cx, cy, radius, fill)
        }
        swatch?.let { color ->
            val dot = radius * DOT_SCALE
            fill.color = color
            canvas.drawCircle(cx, cy, dot, fill)
            if (color == Chalk.BLACK) {
                ring.color = OUTLINE
                canvas.drawCircle(cx, cy, dot, ring)
            }
            if (isSelected) {
                ring.color = SELECTED
                canvas.drawCircle(cx, cy, radius - ring.strokeWidth, ring)
                fill.color = if (color == Chalk.BLACK) OUTLINE else HINT
                canvas.drawCircle(cx, cy, dot * (HINT_MIN + (HINT_MAX - HINT_MIN) * thicknessHint), fill)
            }
        }
        icon?.let { drawable ->
            if (isSelected) {
                fill.color = SELECTED
                canvas.drawCircle(cx, cy, radius - ring.strokeWidth / 2, fill)
            }
            val half = (radius * ICON_SCALE).toInt()
            drawable.setBounds(cx.toInt() - half, cy.toInt() - half, cx.toInt() + half, cy.toInt() + half)
            drawable.setTint(if (isSelected) SELECTED_ICON else ICON)
            drawable.alpha = if (isEnabled) 255 else DISABLED_ALPHA
            drawable.draw(canvas)
        }
    }

    private companion object {
        const val FLOATING_SIZE_DP = 44f
        const val RING_DP = 2f
        const val DOT_SCALE = 0.62f
        const val ICON_SCALE = 0.55f
        const val DISABLED_ALPHA = 80
        const val HINT_MIN = 0.12f
        const val HINT_MAX = 0.62f
        const val HINT = 0x66000000
        const val FLOATING_BACKGROUND = 0xCC1E1E1E.toInt()
        const val OUTLINE = 0xFF6E6E6E.toInt()
        const val SELECTED = 0xFFFFFFFF.toInt()
        const val ICON = 0xFFFFFFFF.toInt()
        const val SELECTED_ICON = 0xFF000000.toInt()
    }
}
