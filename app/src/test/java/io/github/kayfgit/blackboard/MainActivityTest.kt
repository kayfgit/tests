package io.github.kayfgit.blackboard

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp")
class MainActivityTest {
    private val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    private val activity get() = controller.get()

    private fun drawSomething() = Touch(activity.boardView).stroke(50f to 50f, 150f to 80f)

    @Test
    fun `opens straight onto a black board with the tools on top`() {
        assertTrue(activity.boardView.isShown)
        assertTrue(activity.toolbar.isShown)
        assertTrue(activity.homeButton.isShown)
        assertTrue(activity.toggleButton.isShown)
        assertNull("no action bar or menu", activity.actionBar)
        assertEquals(Color.BLACK, (activity.window.decorView.background as ColorDrawable).color)
    }

    @Test
    fun `the toolbar fits on a 360dp phone`() {
        val root = activity.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(
                (360 * root.resources.displayMetrics.density).toInt(),
                View.MeasureSpec.EXACTLY,
            ),
            View.MeasureSpec.makeMeasureSpec(
                (780 * root.resources.displayMetrics.density).toInt(),
                View.MeasureSpec.EXACTLY,
            ),
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        val location = IntArray(2)
        activity.toolbar.getLocationInWindow(location)
        assertTrue(location[0] >= 0)
        assertTrue(location[0] + activity.toolbar.width <= root.width)
    }

    @Test
    fun `picking a color sets the chalk and puts the hand down`() {
        activity.toolbar.hand.performClick()
        activity.toolbar.swatches[2].performClick()
        assertEquals(Chalk.colors[2], activity.board.color)
        assertEquals(Tool.DRAW, activity.board.tool)
        assertTrue(activity.toolbar.swatches[2].isSelected)
    }

    @Test
    fun `the hand button toggles moving without drawing`() {
        activity.toolbar.hand.performClick()
        assertEquals(Tool.PAN, activity.board.tool)
        assertTrue(activity.toolbar.hand.isSelected)
        drawSomething()
        assertTrue("nothing drawn with the hand", activity.board.strokes.isEmpty())
        assertTrue("but the board moved", activity.board.camera != Camera())

        activity.toolbar.hand.performClick()
        assertEquals(Tool.DRAW, activity.board.tool)
        assertFalse(activity.toolbar.hand.isSelected)
        drawSomething()
        assertEquals(1, activity.board.strokes.size)
    }

    @Test
    fun `undo takes back the last stroke and is greyed out when there is nothing left`() {
        assertFalse(activity.toolbar.undo.isEnabled)
        drawSomething()
        drawSomething()
        assertTrue("drawing turns undo on", activity.toolbar.undo.isEnabled)
        activity.toolbar.undo.performClick()
        assertEquals(1, activity.board.strokes.size)
        activity.toolbar.undo.performClick()
        assertTrue(activity.board.strokes.isEmpty())
        assertFalse(activity.toolbar.undo.isEnabled)
    }

    @Test
    fun `the toggle hides and shows the tools`() {
        activity.toggleButton.performClick()
        assertFalse(activity.toolbar.isShown)
        assertFalse(activity.homeButton.isShown)
        assertTrue("the toggle itself stays", activity.toggleButton.isShown)
        assertEquals(activity.getString(R.string.show_tools), activity.toggleButton.contentDescription)
        // Drawing still works with the tools hidden.
        drawSomething()
        assertEquals(1, activity.board.strokes.size)

        activity.toggleButton.performClick()
        assertTrue(activity.toolbar.isShown)
        assertTrue(activity.homeButton.isShown)
        assertEquals(activity.getString(R.string.hide_tools), activity.toggleButton.contentDescription)
    }

    @Test
    fun `the home button brings the board back to the start`() {
        drawSomething()
        activity.board.camera = Camera(BigDecimal("-7e900"), BigDecimal("3e12"), 1234.0, 1.5)
        activity.homeButton.performClick()
        assertEquals(Camera(), activity.board.camera)
        assertEquals(1, activity.board.strokes.size)
    }

    @Test
    fun `asks for no permissions at all, so it cannot go online`() {
        val info = activity.packageManager.getPackageInfo(activity.packageName, PackageManager.GET_PERMISSIONS)
        assertTrue(info.requestedPermissions.isNullOrEmpty())
    }

    @Test
    fun `turning the phone does not restart the board`() {
        val configChanges = activity.packageManager.getActivityInfo(activity.componentName, 0).configChanges
        assertTrue(configChanges and ActivityInfo.CONFIG_ORIENTATION != 0)
        assertTrue(configChanges and ActivityInfo.CONFIG_SCREEN_SIZE != 0)
    }

    @Test
    fun `the drawing and tool choices survive the activity being recreated`() {
        drawSomething()
        activity.toolbar.swatches[4].performClick()
        activity.toolbar.hand.performClick()
        activity.toggleButton.performClick()
        val board = activity.board
        controller.recreate()
        val recreated = controller.get()
        assertSame(board, recreated.board)
        assertEquals(1, recreated.board.strokes.size)
        assertTrue(recreated.toolbar.hand.isSelected)
        assertTrue(recreated.toolbar.swatches[4].isSelected)
        assertFalse(recreated.toolbar.isShown)
        assertTrue(recreated.toolbar.undo.isEnabled)
    }
}
