package io.github.kayfgit.blackboard

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The small looping chalk animation at the top of each welcome card. */
class WelcomeArt(context: Context) : View(context) {
    enum class Kind { WELCOME, CHALK, GESTURES, TEXT, UNDO }

    var kind: Kind = Kind.WELCOME
        set(value) {
            field = value
            invalidate()
        }

    /** Where in the loop the animation is, 0 until 1. */
    var time = 0f
        private set

    private val density = resources.displayMetrics.density
    private val chalk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Chalk.colors[0]
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val typed = TextStyle.paint().apply { color = Chalk.colors[0] }
    private val undoIcon = context.getDrawable(R.drawable.ic_undo)!!.mutate().apply { setTint(Chalk.colors[0]) }
    private val path = Path()
    private val piece = Path()
    private val measure = PathMeasure()
    private val rect = RectF()

    private val loop = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = LOOP_MS
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            time = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        loop.start()
    }

    override fun onDetachedFromWindow() {
        loop.cancel()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(getDefaultSize(0, widthMeasureSpec), (HEIGHT_DP * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        // With animations turned off (an accessibility setting), or the loop stopped, show the
        // moment that tells the story.
        if (!ValueAnimator.areAnimatorsEnabled() || !loop.isRunning) time = still(kind)
        when (kind) {
            Kind.WELCOME -> welcome(canvas)
            Kind.CHALK -> chalks(canvas)
            Kind.GESTURES -> gestures(canvas)
            Kind.TEXT -> text(canvas)
            Kind.UNDO -> undo(canvas)
        }
    }

    private fun still(kind: Kind): Float = when (kind) {
        Kind.WELCOME, Kind.CHALK, Kind.TEXT -> 0.8f
        Kind.GESTURES -> 0.15f
        Kind.UNDO -> 0.45f
    }

    /** Fades everything out at the end of the loop, so it can start again cleanly. */
    private fun fadeOut(): Int = (255 * ((1f - time) / FADE).coerceIn(0f, 1f)).toInt()

    private fun ease(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3 - 2 * c)
    }

    /** Draws [fraction] of [shape] (from its start, contour by contour) with [paint]. */
    private fun partly(canvas: Canvas, shape: Path, fraction: Float, paint: Paint) {
        if (fraction <= 0f) return
        var left = fraction * totalLength(shape)
        piece.rewind()
        measure.setPath(shape, false)
        do {
            val length = measure.length
            if (left > 0f) measure.getSegment(0f, min(left, length), piece, true)
            left -= length
        } while (measure.nextContour())
        canvas.drawPath(piece, paint)
    }

    private fun totalLength(shape: Path): Float {
        measure.setPath(shape, false)
        var total = 0f
        do total += measure.length while (measure.nextContour())
        return total
    }

    /** A loopy line of chalk writing itself. */
    private fun welcome(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        path.rewind()
        val left = w * 0.18f
        val span = w * 0.64f
        path.moveTo(left, h * 0.62f)
        for (i in 1..120) {
            val t = i / 120f
            // Loops like joined-up "eeee": the pen runs back a little at the top of each one.
            val x = left + span * t - sin(t * 10 * PI).toFloat() * h * 0.1f
            val y = h * 0.52f + cos(t * 10 * PI).toFloat() * h * 0.17f
            path.lineTo(x, y)
        }
        chalk.strokeWidth = 4 * density
        chalk.color = Chalk.colors[0]
        chalk.alpha = fadeOut()
        partly(canvas, path, ease(time / 0.7f), chalk)
    }

    /** Three strokes, each in another chalk and thickness. */
    private fun chalks(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val widths = floatArrayOf(2f, 5f, 10f)
        val colors = intArrayOf(Chalk.colors[0], Chalk.colors[1], Chalk.colors[4])
        for (i in 0..2) {
            path.rewind()
            val y = h * (0.28f + 0.22f * i)
            path.moveTo(w * 0.2f, y)
            path.cubicTo(w * 0.4f, y - h * 0.16f, w * 0.6f, y + h * 0.16f, w * 0.8f, y)
            chalk.strokeWidth = widths[i] * density
            chalk.color = colors[i]
            chalk.alpha = fadeOut()
            partly(canvas, path, ease((time - i * 0.22f) / 0.25f), chalk)
        }
    }

    /** Two fingers pinching and twisting a little board. */
    private fun gestures(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val wave = sin(time * 2 * PI).toFloat()
        val scale = 1f + 0.22f * wave
        val turn = 18f * sin(time * 2 * PI + PI / 3).toFloat()
        val half = height * 0.24f * scale
        canvas.save()
        canvas.rotate(turn, cx, cy)
        rect.set(cx - half, cy - half, cx + half, cy + half)
        chalk.strokeWidth = 2 * density
        chalk.color = Chalk.colors[0]
        chalk.alpha = 255
        canvas.drawRoundRect(rect, 6 * density, 6 * density, chalk)
        chalk.strokeWidth = 3 * density
        chalk.color = Chalk.colors[6]
        canvas.drawLine(cx - half * 0.5f, cy + half * 0.3f, cx + half * 0.5f, cy - half * 0.3f, chalk)
        fill.color = Chalk.colors[0]
        fill.alpha = 90
        val reach = half * 1.25f
        canvas.drawCircle(cx - reach, cy - reach * 0.55f, 11 * density, fill)
        canvas.drawCircle(cx + reach, cy + reach * 0.55f, 11 * density, fill)
        canvas.restore()
    }

    /** Printed handwriting that turns into typed text. */
    private fun text(canvas: Canvas) {
        val h = height.toFloat()
        val size = h * 0.42f
        val left = width / 2f - size * 0.55f
        val base = h * 0.7f
        path.rewind()
        // "Hi": two stems and a bar, then an i with its dot.
        path.moveTo(left, base - size)
        path.lineTo(left, base)
        path.moveTo(left + size * 0.55f, base - size)
        path.lineTo(left + size * 0.55f, base)
        path.moveTo(left, base - size * 0.5f)
        path.lineTo(left + size * 0.55f, base - size * 0.5f)
        path.moveTo(left + size * 0.9f, base - size * 0.6f)
        path.lineTo(left + size * 0.9f, base)
        path.moveTo(left + size * 0.9f, base - size * 0.86f)
        path.lineTo(left + size * 0.9f, base - size * 0.84f)
        val morph = ease((time - 0.55f) / 0.12f)
        chalk.strokeWidth = 4 * density
        chalk.color = Chalk.colors[0]
        chalk.alpha = (255 * (1 - morph)).toInt()
        partly(canvas, path, ease(time / 0.45f), chalk)
        typed.textSize = size / TextStyle.capHeightRatio(typed)
        typed.alpha = (morph * fadeOut()).toInt()
        canvas.drawText("Hi", left - size * 0.04f, base, typed)
    }

    /** A stroke drawn, then taken back. */
    private fun undo(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        path.rewind()
        path.moveTo(w * 0.22f, h * 0.65f)
        path.cubicTo(w * 0.35f, h * 0.1f, w * 0.5f, h * 0.95f, w * 0.7f, h * 0.35f)
        val drawn = ease(time / 0.4f) - ease((time - 0.55f) / 0.3f)
        chalk.strokeWidth = 5 * density
        chalk.color = Chalk.colors[5]
        chalk.alpha = 255
        partly(canvas, path, drawn, chalk)
        val icon = (24 * density).toInt()
        val glow = sin(ease((time - 0.5f) / 0.4f) * PI).toFloat()
        undoIcon.alpha = (255 * glow).toInt()
        val x = (w * 0.8f).toInt()
        val y = (h / 2 - icon / 2).toInt()
        undoIcon.setBounds(x, y, x + icon, y + icon)
        undoIcon.draw(canvas)
    }

    private companion object {
        const val LOOP_MS = 3200L
        const val HEIGHT_DP = 112f
        const val FADE = 0.1f
    }
}
