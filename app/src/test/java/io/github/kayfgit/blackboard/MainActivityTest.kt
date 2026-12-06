package io.github.kayfgit.blackboard

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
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
import org.robolectric.Shadows.shadowOf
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
        assertTrue("nothing drawn with the hand", activity.board.items.isEmpty())
        assertTrue("but the board moved", activity.board.camera != Camera())

        activity.toolbar.hand.performClick()
        assertEquals(Tool.DRAW, activity.board.tool)
        assertFalse(activity.toolbar.hand.isSelected)
        drawSomething()
        assertEquals(1, activity.board.items.size)
    }

    @Test
    fun `undo takes back the last stroke and is greyed out when there is nothing left`() {
        assertFalse(activity.toolbar.undo.isEnabled)
        drawSomething()
        drawSomething()
        assertTrue("drawing turns undo on", activity.toolbar.undo.isEnabled)
        activity.toolbar.undo.performClick()
        assertEquals(1, activity.board.items.size)
        activity.toolbar.undo.performClick()
        assertTrue(activity.board.items.isEmpty())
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
        assertEquals(1, activity.board.items.size)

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
        assertEquals(1, activity.board.items.size)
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
        assertEquals(1, recreated.board.items.size)
        assertTrue(recreated.toolbar.hand.isSelected)
        assertTrue(recreated.toolbar.swatches[4].isSelected)
        assertFalse(recreated.toolbar.isShown)
        assertTrue(recreated.toolbar.undo.isEnabled)
    }

    private fun tapBoard(x: Float, y: Float) = Touch(activity.boardView).stroke(x to y)

    private fun type(text: String) {
        activity.editor.view!!.setText(text)
        activity.editor.view!!.onEditorAction(EditorInfo.IME_ACTION_DONE)
    }

    // Thickness

    @Test
    fun `tapping the chalk in hand opens the thickness picker, and again closes it`() {
        assertFalse(activity.thicknessPicker.isShown)
        activity.toolbar.swatches[0].performClick()
        assertTrue(activity.thicknessPicker.isShown)
        activity.toolbar.swatches[0].performClick()
        assertFalse(activity.thicknessPicker.isShown)
    }

    @Test
    fun `picking another color does not open the picker`() {
        activity.toolbar.swatches[3].performClick()
        assertFalse(activity.thicknessPicker.isShown)
    }

    @Test
    fun `touching the board closes the picker without drawing`() {
        activity.toolbar.swatches[0].performClick()
        drawSomething()
        assertFalse(activity.thicknessPicker.isShown)
        assertTrue(activity.board.items.isEmpty())
    }

    @Test
    fun `the picker sets how thick new chalk is`() {
        activity.toolbar.swatches[0].performClick()
        val picker = activity.thicknessPicker
        picker.measure(0, 0)
        picker.layout(0, 0, picker.measuredWidth, picker.measuredHeight)
        Touch(picker).stroke(picker.xFor(10f) to picker.height / 2f)
        assertEquals(10f, activity.board.thickness, 0.05f)
        assertEquals(activity.board.thickness, activity.thicknessPicker.thickness, 0f)
        activity.thicknessPicker.visibility = View.GONE
        drawSomething()
        val density = activity.resources.displayMetrics.density
        assertEquals(10f * density, (activity.board.items.single() as Stroke).halfWidth, 0.05f * density)
        assertEquals(activity.board.thicknessFraction, activity.toolbar.swatches[0].thicknessHint, 0f)
    }

    // Turning the phone

    @Test
    fun `the board is portrait-only so it never jumps when the phone turns`() {
        val info = activity.packageManager.getActivityInfo(activity.componentName, 0)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, info.screenOrientation)
    }

    @Test
    fun `turning the phone turns the icons and nothing else`() {
        drawSomething()
        val camera = activity.board.camera
        activity.onDeviceOrientation(90)
        assertEquals(270, activity.iconTurn)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        for (button in activity.toolbar.buttons + activity.homeButton + activity.toggleButton) {
            assertEquals(-90f, button.rotation, 0.5f)
        }
        assertSame(camera, activity.board.camera)
        activity.onDeviceOrientation(5)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        assertEquals(0, activity.iconTurn)
        assertEquals(0f, activity.toolbar.undo.rotation, 0.5f)
    }

    // Text

    @Test
    fun `the text button toggles the text tool`() {
        activity.toolbar.text.performClick()
        assertEquals(Tool.TEXT, activity.board.tool)
        assertTrue(activity.toolbar.text.isSelected)
        activity.toolbar.text.performClick()
        assertEquals(Tool.DRAW, activity.board.tool)
    }

    @Test
    fun `with the text tool a tap opens typing right there and Done places the text`() {
        activity.toolbar.swatches[1].performClick()
        activity.toolbar.text.performClick()
        tapBoard(100f, 200f)
        assertTrue(activity.editor.isOpen)
        assertTrue(activity.editor.view!!.isFocused)
        type("Hello")
        assertFalse(activity.editor.isOpen)
        val text = activity.board.items.single() as TextItem
        assertEquals("Hello", text.text)
        assertEquals(Chalk.colors[1], text.color)
        val density = activity.resources.displayMetrics.density
        assertEquals(activity.board.thickness * density * TextStyle.SIZE_PER_THICKNESS, text.size, 0.01f)
        // Its first line is centred on the tap.
        val placement = Placement.of(text, activity.board.camera, activity.boardView.controller.viewport)
        assertEquals(100.0, placement.x, 0.5)
        assertEquals(200.0, placement.y + TextStyle.paint().apply { textSize = text.size }.fontSpacing / 2, 0.5)
        assertTrue(activity.toolbar.undo.isEnabled)
    }

    @Test
    fun `typing nothing places nothing`() {
        activity.toolbar.text.performClick()
        tapBoard(100f, 200f)
        type("   ")
        assertTrue(activity.board.items.isEmpty())
    }

    @Test
    fun `touching the board while typing finishes the text without drawing`() {
        activity.toolbar.text.performClick()
        tapBoard(100f, 200f)
        activity.editor.view!!.setText("Hi")
        drawSomething()
        assertFalse(activity.editor.isOpen)
        assertEquals("Hi", (activity.board.items.single() as TextItem).text)
    }

    @Test
    fun `tapping text edits it, and emptying it removes it, each undoable`() {
        activity.toolbar.text.performClick()
        tapBoard(100f, 200f)
        type("Helo")
        tapBoard(110f, 200f)
        assertEquals("Helo", activity.editor.text)
        assertSame(activity.board.items.single(), activity.boardView.hiddenItem)
        type("Hello")
        assertEquals("Hello", (activity.board.items.single() as TextItem).text)
        assertNull(activity.boardView.hiddenItem)
        tapBoard(110f, 200f)
        type("")
        assertTrue(activity.board.items.isEmpty())
        activity.toolbar.undo.performClick()
        assertEquals("Hello", (activity.board.items.single() as TextItem).text)
        activity.toolbar.undo.performClick()
        assertEquals("Helo", (activity.board.items.single() as TextItem).text)
        activity.toolbar.undo.performClick()
        assertTrue(activity.board.items.isEmpty())
    }

    @Test
    fun `picking a color while typing recolors the text`() {
        activity.toolbar.text.performClick()
        tapBoard(100f, 200f)
        activity.toolbar.swatches[6].performClick()
        type("Blue")
        assertEquals(Chalk.colors[6], (activity.board.items.single() as TextItem).color)
        assertEquals(Tool.TEXT, activity.board.tool)
    }

    @Test
    fun `text typed with the phone sideways reads upright for the person`() {
        activity.onDeviceOrientation(90)
        activity.toolbar.text.performClick()
        tapBoard(200f, 300f)
        type("Sideways")
        val text = activity.board.items.single() as TextItem
        assertEquals(Math.toRadians(270.0), text.rotation + activity.board.camera.rotation, 1e-9)
    }
}
