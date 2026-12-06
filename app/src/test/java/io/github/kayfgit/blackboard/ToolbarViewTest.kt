package io.github.kayfgit.blackboard

import android.app.Activity
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ToolbarViewTest {
    private lateinit var toolbar: ToolbarView
    private val events = mutableListOf<String>()

    @Before
    fun setUp() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        toolbar = ToolbarView(
            activity,
            Chalk.colors,
            onHand = { events += "hand" },
            onText = { events += "text" },
            onColor = { events += "color ${Chalk.colors.indexOf(it)}" },
            onUndo = { events += "undo" },
        )
        // Attached to a window, like in the app: Android only delivers clicks to attached views.
        activity.setContentView(
            FrameLayout(activity).apply {
                addView(
                    toolbar,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
            },
        )
        shadowOf(Looper.getMainLooper()).idle()
        layOut(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
    }

    private fun layOut(widthSpec: Int) {
        toolbar.measure(widthSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        toolbar.layout(0, 0, toolbar.measuredWidth, toolbar.measuredHeight)
    }

    private fun tap(view: View) {
        Touch(toolbar).stroke((view.left + view.width / 2f) to (view.top + view.height / 2f))
        // Android delivers the click on the next main-thread tick.
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `the hand is left of the colors and undo is right of them`() {
        assertTrue(toolbar.hand.right <= toolbar.swatches.first().left)
        toolbar.swatches.zipWithNext { a, b -> assertTrue(a.right <= b.left) }
        assertTrue(toolbar.swatches.last().right <= toolbar.undo.left)
        assertEquals(Chalk.colors, toolbar.swatches.map { it.swatch })
    }

    @Test
    fun `tapping the buttons reports what was tapped`() {
        tap(toolbar.hand)
        tap(toolbar.swatches[3])
        tap(toolbar.undo)
        assertEquals(listOf("hand", "color 3", "undo"), events)
    }

    @Test
    fun `shows the tool, the color and whether undo can do anything`() {
        toolbar.show(Tool.PAN, Chalk.colors[2], canUndo = false)
        assertTrue(toolbar.hand.isSelected)
        assertEquals(listOf(2), toolbar.swatches.indices.filter { toolbar.swatches[it].isSelected })
        assertFalse(toolbar.undo.isEnabled)

        toolbar.show(Tool.DRAW, Chalk.colors[5], canUndo = true)
        assertFalse(toolbar.hand.isSelected)
        assertEquals(listOf(5), toolbar.swatches.indices.filter { toolbar.swatches[it].isSelected })
        assertTrue(toolbar.undo.isEnabled)
    }

    @Test
    fun `a disabled undo ignores taps`() {
        toolbar.show(Tool.DRAW, Chalk.colors[0], canUndo = false)
        tap(toolbar.undo)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `fits on a narrow 360dp phone`() {
        val density = toolbar.resources.displayMetrics.density
        val available = ((360 - 12) * density).toInt() // screen minus side margins
        layOut(View.MeasureSpec.makeMeasureSpec(available, View.MeasureSpec.AT_MOST))
        assertTrue("toolbar is ${toolbar.measuredWidth} of $available px", toolbar.measuredWidth <= available)
        assertTrue(toolbar.undo.right <= available)
        // Buttons stay a usable size.
        assertTrue(toolbar.hand.width >= 26 * density)
    }

    @Test
    fun `buttons do not grow past their natural size on wide screens`() {
        val density = toolbar.resources.displayMetrics.density
        layOut(View.MeasureSpec.makeMeasureSpec((2000 * density).toInt(), View.MeasureSpec.AT_MOST))
        assertTrue(toolbar.hand.width <= 40 * density + 1)
    }

    @Test
    fun `every button says what it is to screen readers`() {
        val context = toolbar.context
        assertEquals(context.getString(R.string.hand), toolbar.hand.contentDescription)
        assertEquals(context.getString(R.string.undo), toolbar.undo.contentDescription)
        assertEquals(context.getString(R.string.chalk_white), toolbar.swatches.first().contentDescription)
        assertEquals(context.getString(R.string.chalk_eraser), toolbar.swatches.last().contentDescription)
        (listOf(toolbar.hand, toolbar.undo) + toolbar.swatches).forEach { assertTrue(it.isClickable && it.isFocusable) }
    }
}
