package io.github.kayfgit.blackboard

import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ThicknessViewTest {
    private lateinit var picker: ThicknessView
    private val changes = mutableListOf<Float>()

    @Before
    fun setUp() {
        picker = ThicknessView(ApplicationProvider.getApplicationContext()) { changes += it }
        val spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        picker.measure(spec, spec)
        picker.layout(0, 0, picker.measuredWidth, picker.measuredHeight)
    }

    @Test
    fun `the ends of the track are the thinnest and thickest chalk`() {
        assertEquals(Board.MIN_THICKNESS, picker.valueAt(0f), 1e-4f)
        assertEquals(Board.MAX_THICKNESS, picker.valueAt(picker.width.toFloat()), 1e-4f)
        for (value in listOf(1f, 2.5f, 7f, 12f)) assertEquals(value, picker.valueAt(picker.xFor(value)), 1e-3f)
    }

    @Test
    fun `thin values get more of the track`() {
        val middle = picker.valueAt(picker.width / 2f)
        assertTrue("middle of the track is $middle", middle < (Board.MIN_THICKNESS + Board.MAX_THICKNESS) / 2)
    }

    @Test
    fun `dragging along it changes the thickness smoothly`() {
        val touch = Touch(picker)
        val y = picker.height / 2f
        touch.down(0, picker.xFor(Board.MIN_THICKNESS), y)
        for (x in listOf(0.3f, 0.5f, 0.7f, 0.9f)) touch.move(0 to (picker.width * x to y))
        touch.up(0)
        assertTrue(changes.size >= 5)
        assertTrue("values only grow as the finger moves right", changes.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(changes.last(), picker.thickness, 0f)
    }

    @Test
    fun `screen readers can step it`() {
        picker.thickness = 2.5f
        val info = picker.createAccessibilityNodeInfo()
        assertEquals(2.5f, info.rangeInfo.current, 1e-4f)
        picker.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null)
        assertTrue(picker.thickness > 2.5f)
        val up = picker.thickness
        picker.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null)
        assertTrue(picker.thickness < up)
    }
}
