package io.github.kayfgit.blackboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.ViewGroup
import kotlin.math.min

/**
 * The toolbar: the hand and text tools on the left, the chalk colors in the middle and undo on the
 * right. Buttons shrink to fit narrow screens.
 */
@SuppressLint("ViewConstructor") // Only ever created in code.
class ToolbarView(
    context: Context,
    colors: List<Int>,
    onHand: () -> Unit,
    onText: () -> Unit,
    onColor: (Int) -> Unit,
    onUndo: () -> Unit,
) : ViewGroup(context) {
    private val density = resources.displayMetrics.density
    private val padding = PADDING_DP * density
    private val groupGap = GROUP_GAP_DP * density
    private val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BACKGROUND }
    private val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = DIVIDER
        strokeWidth = density
    }
    private val bounds = RectF()

    val hand =
        RoundButton(context, context.getDrawable(R.drawable.ic_hand), description = context.getString(R.string.hand))
    val text =
        RoundButton(context, context.getDrawable(R.drawable.ic_text), description = context.getString(R.string.text))
    val swatches: List<RoundButton> = colors.mapIndexed { i, color ->
        RoundButton(
            context,
            swatch = color,
            description = context.getString(
                Chalk.names.getOrElse(i) {
                    R.string.chalk
                },
            ),
        )
    }
    val undo =
        RoundButton(context, context.getDrawable(R.drawable.ic_undo), description = context.getString(R.string.undo))
    private val tools = listOf(hand, text)
    private val items = tools + swatches + undo

    /** Every button, for turning icons with the phone. */
    val buttons: List<RoundButton> get() = items

    init {
        setWillNotDraw(false)
        items.forEach(::addView)
        hand.setOnClickListener { onHand() }
        text.setOnClickListener { onText() }
        swatches.forEach { button -> button.setOnClickListener { onColor(button.swatch!!) } }
        undo.setOnClickListener { onUndo() }
    }

    /** Reflects the board's state: tool, color, thickness (as a fraction 0..1) and whether undo can do anything. */
    fun show(tool: Tool, color: Int, canUndo: Boolean, thickness: Float = 0.3f) {
        hand.isSelected = tool == Tool.PAN
        text.isSelected = tool == Tool.TEXT
        swatches.forEach {
            it.isSelected = it.swatch == color
            it.thicknessHint = thickness
        }
        undo.isEnabled = canUndo
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxItem = MAX_ITEM_DP * density
        val chrome = 2 * padding + 2 * groupGap
        val available = when (MeasureSpec.getMode(widthMeasureSpec)) {
            MeasureSpec.UNSPECIFIED -> Float.MAX_VALUE
            else -> MeasureSpec.getSize(widthMeasureSpec).toFloat()
        }
        val item = min(maxItem, (available - chrome) / items.size).toInt().coerceAtLeast(1)
        val childSpec = MeasureSpec.makeMeasureSpec(item, MeasureSpec.EXACTLY)
        items.forEach { it.measure(childSpec, childSpec) }
        setMeasuredDimension((items.size * item + chrome).toInt(), (item + 2 * padding).toInt())
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        var x = padding
        val top = padding.toInt()
        for (child in items) {
            child.layout(x.toInt(), top, x.toInt() + child.measuredWidth, top + child.measuredHeight)
            x += child.measuredWidth
            if (child === tools.last() || child === swatches.last()) x += groupGap
        }
    }

    override fun onDraw(canvas: Canvas) {
        bounds.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(bounds, height / 2f, height / 2f, background)
        val inset = height * DIVIDER_INSET
        for (x in listOf(tools.last().right + groupGap / 2, undo.left - groupGap / 2)) {
            canvas.drawLine(x, inset, x, height - inset, divider)
        }
    }

    override fun shouldDelayChildPressedState(): Boolean = false

    private companion object {
        const val MAX_ITEM_DP = 40f
        const val PADDING_DP = 6f
        const val GROUP_GAP_DP = 9f
        const val DIVIDER_INSET = 0.28f
        const val BACKGROUND = 0xCC1E1E1E.toInt()
        const val DIVIDER = 0x55FFFFFF
    }
}
