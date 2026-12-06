package io.github.kayfgit.blackboard

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min

/** One page of the welcome: what it says, what it shows, and which real buttons it lights up. */
class WelcomeStep(
    val title: Int,
    val body: Int,
    val art: WelcomeArt.Kind,
    /** Groups of views; each group gets one spotlight around all of its views. */
    val spotlights: () -> List<List<View>> = { emptyList() },
)

/**
 * The first-launch tour: a card with a little animation and a few words per step, over a dimmed
 * screen with spotlights on the buttons being explained. Tap Next (or anywhere) to go on, Skip to
 * leave. [onFinished] runs once, when the tour is finished or skipped.
 */
@SuppressLint("ViewConstructor")
class WelcomeView(context: Context, private val steps: List<WelcomeStep>, private val onFinished: () -> Unit) :
    FrameLayout(context) {
    var step = 0
        private set
    var finished = false
        private set

    val art = WelcomeArt(context)
    val title = TextView(context)
    val body = TextView(context)
    val skip = textButton(R.string.welcome_skip, primary = false)
    val next = textButton(R.string.welcome_next, primary = true)
    val card = LinearLayout(context)
    private val dots = Dots(context, steps.size)

    private val density = resources.displayMetrics.density
    private val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = Color.WHITE
    }
    private val rect = RectF()
    private val here = IntArray(2)
    private val there = IntArray(2)

    /** Spotlights fade from the previous step's to this step's as this goes from 0 to 1. */
    private var fade = 1f
    private var previous = -1
    private val fader = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = SPOTLIGHT_MS
        interpolator = DecelerateInterpolator()
        addUpdateListener {
            fade = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        setWillNotDraw(false)
        isClickable = true
        contentDescription = null
        val words = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // Screen readers read each step out as it appears.
            accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
            addView(title)
            addView(body)
        }
        title.apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        body.apply {
            setTextColor(BODY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setLineSpacing(0f, 1.25f)
            minLines = 3
            setPadding(0, dp(8), 0, 0)
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(20), 0, 0)
            addView(dots, LinearLayout.LayoutParams(0, dp(24), 1f))
            addView(skip)
            addView(next, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(4) })
        }
        card.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(16), dp(24), dp(20))
            background = GradientDrawable().apply {
                setColor(CARD)
                cornerRadius = 28f * density
            }
            elevation = 12f * density
            isClickable = true // taps on the card itself don't skip ahead
            addView(art, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(words)
            addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        addView(card, LayoutParams(WRAP, WRAP))
        next.setOnClickListener { next() }
        skip.setOnClickListener { finish() }
        show(0)
        alpha = 0f
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animate().alpha(1f).setDuration(APPEAR_MS).start()
        card.translationY = dp(24).toFloat()
        card.animate().translationY(0f).setDuration(APPEAR_MS).setInterpolator(DecelerateInterpolator()).start()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        card.layoutParams.width = min(width - dp(32), dp(CARD_MAX_DP))
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        // The card sits a little above the middle, clear of the toolbar at the bottom.
        val w = right - left
        val h = bottom - top
        val x = (w - card.measuredWidth) / 2
        val y = ((h * CARD_CENTER) - card.measuredHeight / 2f).toInt().coerceAtLeast(dp(32))
        card.layout(x, y, x + card.measuredWidth, y + card.measuredHeight)
    }

    /** Goes to the next step, or finishes after the last one. */
    fun next() {
        if (finished) return
        if (step == steps.lastIndex) finish() else show(step + 1)
    }

    /** Ends the tour (also what Skip and Back do). */
    fun finish() {
        if (finished) return
        finished = true
        onFinished()
        animate().alpha(0f).setDuration(DISAPPEAR_MS).withEndAction { (parent as? ViewGroup)?.removeView(this) }.start()
    }

    private fun show(index: Int) {
        val first = step == index && previous == -1
        previous = if (first) -1 else step
        step = index
        val s = steps[index]
        val apply = {
            title.setText(s.title)
            body.setText(s.body)
            art.kind = s.art
            next.setText(if (index == steps.lastIndex) R.string.welcome_start else R.string.welcome_next)
            skip.visibility = if (index == steps.lastIndex) INVISIBLE else VISIBLE
            dots.current = index
            dots.contentDescription = resources.getString(R.string.welcome_step, index + 1, steps.size)
        }
        if (first) {
            apply()
        } else {
            // The words slide out a little and the new ones slide in.
            val words = listOf(art, title, body)
            words.forEach { it.animate().cancel() }
            words.forEach {
                it.animate().alpha(0f).translationY(-dp(6).toFloat()).setDuration(OUT_MS).withEndAction {
                    if (it === art) {
                        apply()
                        words.forEach { view ->
                            view.translationY = dp(6).toFloat()
                            view.animate().alpha(1f).translationY(0f).setDuration(IN_MS)
                                .setInterpolator(DecelerateInterpolator()).start()
                        }
                    }
                }.start()
            }
            fader.cancel()
            fade = 0f
            fader.start()
        }
        invalidate()
    }

    /** The spotlights of a step, in this view's coordinates. */
    fun spotlights(index: Int = step): List<RectF> {
        getLocationInWindow(here)
        return steps[index].spotlights().mapNotNull { group ->
            val shown = group.filter { it.isShown && it.width > 0 }
            if (shown.isEmpty()) return@mapNotNull null
            val box = RectF()
            for (view in shown) {
                view.getLocationInWindow(there)
                val l = (there[0] - here[0]).toFloat()
                val t = (there[1] - here[1]).toFloat()
                val r = RectF(l, t, l + view.width, t + view.height)
                if (box.isEmpty) box.set(r) else box.union(r)
            }
            box.inset(-SPOTLIGHT_PAD_DP * density, -SPOTLIGHT_PAD_DP * density)
            box
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        canvas.drawColor(DIM)
        val lights = listOf(previous to 1f - fade, step to fade).filter { it.first >= 0 && it.second > 0f }
        for ((index, strength) in lights) {
            clear.alpha = (255 * strength).toInt()
            for (r in spotlights(index)) {
                val radius = min(r.width(), r.height()) / 2
                canvas.drawRoundRect(r, radius, radius, clear)
            }
        }
        canvas.restore()
        for ((index, strength) in lights) {
            ring.alpha = (RING_ALPHA * strength).toInt()
            for (r in spotlights(index)) {
                val radius = min(r.width(), r.height()) / 2
                canvas.drawRoundRect(r, radius, radius, ring)
            }
        }
        super.dispatchDraw(canvas)
    }

    /** A tap anywhere outside the card goes on to the next step; nothing reaches the board. */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) next()
        return true
    }

    private fun dp(value: Number) = (value.toFloat() * density).toInt()

    private fun textButton(text: Int, primary: Boolean) = TextView(context).apply {
        setText(text)
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val d = resources.displayMetrics.density
        setPadding((18 * d).toInt(), (10 * d).toInt(), (18 * d).toInt(), (10 * d).toInt())
        minHeight = (44 * d).toInt()
        val shape = GradientDrawable().apply {
            cornerRadius = 22f * d
            setColor(if (primary) Color.WHITE else Color.TRANSPARENT)
        }
        val mask = GradientDrawable().apply {
            cornerRadius = 22f * d
            setColor(Color.WHITE)
        }
        background = RippleDrawable(ColorStateList.valueOf(if (primary) 0x33000000 else 0x33FFFFFF), shape, mask)
        setTextColor(if (primary) Color.BLACK else BODY)
        isClickable = true
        isFocusable = true
        accessibilityDelegate = object : AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Button::class.java.name
            }
        }
    }

    /** Which step this is, as a row of dots; the current one is a longer dash. */
    private class Dots(context: Context, private val count: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val density = resources.displayMetrics.density
        private val box = RectF()
        private var shown = 0f
        private val slide = ValueAnimator().apply {
            duration = SPOTLIGHT_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                shown = it.animatedValue as Float
                invalidate()
            }
        }

        var current = 0
            set(value) {
                if (field == value) return
                field = value
                slide.cancel()
                slide.setFloatValues(shown, value.toFloat())
                slide.start()
            }

        override fun onDraw(canvas: Canvas) {
            val dot = 6 * density
            val gap = 6 * density
            val long = 18 * density
            var x = 0f
            val cy = height / 2f
            for (i in 0 until count) {
                val near = (1f - kotlin.math.abs(shown - i)).coerceIn(0f, 1f)
                val w = dot + (long - dot) * near
                paint.color = Color.WHITE
                paint.alpha = (90 + 165 * near).toInt()
                box.set(x, cy - dot / 2, x + w, cy + dot / 2)
                canvas.drawRoundRect(box, dot / 2, dot / 2, paint)
                x += w + gap
            }
        }
    }

    private companion object {
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val DIM = 0xB3000000.toInt()
        const val CARD = 0xFF1C1C1E.toInt()
        const val BODY = 0xB3FFFFFF.toInt()
        const val RING_ALPHA = 140
        const val CARD_MAX_DP = 380
        const val CARD_CENTER = 0.4f
        const val SPOTLIGHT_PAD_DP = 6f
        const val SPOTLIGHT_MS = 320L
        const val APPEAR_MS = 380L
        const val DISAPPEAR_MS = 260L
        const val OUT_MS = 120L
        const val IN_MS = 220L
    }
}
