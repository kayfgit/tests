package io.github.kayfgit.blackboard

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import java.math.BigDecimal
import kotlin.math.cos
import kotlin.math.sin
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
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp")
class MainActivityTest {
    private val controller = run {
        // Someone who has already been through the welcome (WelcomeTest covers it).
        androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences(MainActivity.PREFERENCES, android.content.Context.MODE_PRIVATE)
            .edit().putBoolean(MainActivity.WELCOMED, true).commit()
        Robolectric.buildActivity(MainActivity::class.java).setup()
    }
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
        assertEquals(TextStyle.sizeFor(activity.board.thickness) * density, text.size, 0.01f)
        // Its first line is centred on the tap.
        val placement = Placement.of(text, activity.board.camera, activity.boardView.controller.viewport)
        assertEquals(100.0, placement.x, 0.5)
        assertEquals(200.0, placement.y + TextStyle.paint().apply { textSize = text.size }.fontSpacing / 2, 0.5)
        assertTrue(activity.toolbar.undo.isEnabled)
    }

    @Test
    fun `thicker chalk types bigger text, but never too big for a phone`() {
        val sizes = listOf(
            Board.MIN_THICKNESS,
            Board.DEFAULT_THICKNESS,
            8f,
            Board.MAX_THICKNESS,
        ).map(TextStyle::sizeFor)
        assertEquals(sizes.sorted(), sizes)
        assertEquals(20f, TextStyle.sizeFor(Board.DEFAULT_THICKNESS), 1f)
        assertTrue("thinnest is readable: ${sizes.first()}", sizes.first() >= 10f)
        assertTrue("thickest fits a phone: ${sizes.last()}", sizes.last() <= 56f)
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

    // Handwriting to text

    /** Writes [text] in printed capitals across the screen centre, turned by [turn] degrees. */
    private fun write(text: String, turn: Int = 0) {
        val viewport = activity.boardView.controller.viewport
        val angle = Math.toRadians(turn.toDouble())
        val touch = Touch(activity.boardView)
        for (stroke in Handwriting.write(text, x = -100.0, baseline = 25.0, size = 50.0)) {
            val points = (0 until stroke.size / 2).map { i ->
                val u = stroke[2 * i]
                val v = stroke[2 * i + 1]
                (viewport.centerX + cos(angle) * u - sin(angle) * v).toFloat() to
                    (viewport.centerY + sin(angle) * u + cos(angle) * v).toFloat()
            }
            touch.stroke(*points.toTypedArray())
        }
    }

    /** Lets the pause pass and waits for the recogniser, which runs off the main thread. */
    private fun pauseAndRead() {
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(java.time.Duration.ofMillis(1100))
        repeat(200) {
            looper.idle()
            if (activity.board.items.any { it is TextItem }) return
            Thread.sleep(25)
        }
    }

    @Test
    fun `with the text tool, handwriting turns into text where it was written`() {
        activity.toolbar.swatches[2].performClick()
        activity.toolbar.text.performClick()
        write("HELLO")
        assertEquals(8, activity.board.items.size)
        pauseAndRead()
        val text = activity.board.items.single() as TextItem
        assertEquals("HELLO", text.text)
        assertEquals(Chalk.colors[2], text.color)
        val viewport = activity.boardView.controller.viewport
        val placement = Placement.of(text, activity.board.camera, viewport)
        val paint = TextStyle.paint().apply { textSize = text.size }
        assertEquals(
            "capitals as tall as written",
            50.0,
            text.size * TextStyle.capHeightRatio(paint) * placement.ratio,
            1.0,
        )
        assertEquals("starts where the writing started", viewport.centerX - 100, placement.x, 6.0)
        val baseline = placement.y - paint.fontMetrics.ascent * placement.ratio
        assertEquals("sits on the same line", viewport.centerY + 25, baseline, 2.0)
        // One undo brings the handwriting back.
        activity.toolbar.undo.performClick()
        assertEquals(8, activity.board.items.size)
        assertTrue(activity.board.items.all { it is Stroke })
    }

    @Test
    fun `writing sideways reads sideways`() {
        activity.onDeviceOrientation(90)
        activity.toolbar.text.performClick()
        write("147", turn = activity.iconTurn)
        pauseAndRead()
        val text = activity.board.items.single() as TextItem
        assertEquals("147", text.text)
        assertEquals(Math.toRadians(activity.iconTurn.toDouble()), text.rotation + activity.board.camera.rotation, 1e-9)
    }

    @Test
    fun `while the person keeps writing nothing is read`() {
        activity.toolbar.text.performClick()
        write("HE")
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700))
        write("LLO")
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700))
        Thread.sleep(300)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.board.items.all { it is Stroke })
    }

    @Test
    fun `leaving the text tool reads what was written right away`() {
        activity.toolbar.text.performClick()
        write("TEA")
        activity.toolbar.text.performClick()
        pauseAndRead()
        assertEquals("TEA", (activity.board.items.single() as TextItem).text)
    }

    @Test
    fun `ordinary drawing is never turned into text`() {
        write("HELLO")
        pauseAndRead()
        assertTrue(activity.board.items.all { it is Stroke })
    }

    // Erasing

    /** Lets the handwriting pause pass and gives the recogniser time to answer, if it was asked. */
    private fun waitForReading() {
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(java.time.Duration.ofMillis(1100))
        repeat(40) {
            Thread.sleep(25)
            looper.idle()
        }
    }

    /** Back and forth over the area a line of text at (100, 200) covers. */
    private fun scrub() = Touch(activity.boardView).stroke(
        *(0..12).map { i -> (90f + i * 20f) to (if (i % 2 == 0) 180f else 230f) }.toTypedArray(),
    )

    @Test
    fun `erasing text just typed stays erased`() {
        activity.toolbar.text.performClick()
        tapBoard(100f, 200f)
        type("Hello")
        val text = activity.board.items.single()
        activity.toolbar.swatches.last().performClick()
        scrub()
        waitForReading()
        assertEquals(2, activity.board.items.size)
        assertSame(text, activity.board.items[0])
        val eraser = activity.board.items[1] as Stroke
        assertEquals(Chalk.BLACK, eraser.color)
    }

    @Test
    fun `picking the eraser puts the text tool down, and picking chalk again does not bring it back`() {
        activity.toolbar.text.performClick()
        activity.toolbar.swatches.last().performClick()
        assertEquals(Tool.DRAW, activity.board.tool)
        assertFalse(activity.toolbar.text.isSelected)
        activity.toolbar.swatches[0].performClick()
        assertEquals(Tool.DRAW, activity.board.tool)
    }

    @Test
    fun `picking the eraser while typing places the text in its own color`() {
        activity.toolbar.swatches[3].performClick()
        activity.toolbar.text.performClick()
        tapBoard(100f, 200f)
        activity.editor.view!!.setText("Keep me")
        activity.toolbar.swatches.last().performClick()
        assertFalse(activity.editor.isOpen)
        val text = activity.board.items.single() as TextItem
        assertEquals("Keep me", text.text)
        assertEquals(Chalk.colors[3], text.color)
    }

    @Test
    fun `handwriting waiting to be read is read before erasing starts`() {
        activity.toolbar.text.performClick()
        write("TEA")
        activity.toolbar.swatches.last().performClick()
        pauseAndRead()
        assertEquals("TEA", (activity.board.items.single() as TextItem).text)
    }

    @Test
    fun `turning the text tool on while holding the eraser picks up white chalk`() {
        activity.toolbar.swatches.last().performClick()
        activity.toolbar.text.performClick()
        assertEquals(Tool.TEXT, activity.board.tool)
        assertEquals(Chalk.colors.first(), activity.board.color)
        assertTrue(activity.toolbar.swatches.first().isSelected)
    }

    // Reported bugs

    @Test
    fun `moving the board right after writing still turns the writing into text`() {
        activity.toolbar.text.performClick()
        write("TEA")
        Touch(activity.boardView).twoFingers(100f to 300f, 250f to 300f, 140f to 360f, 290f to 360f)
        pauseAndRead()
        assertEquals("TEA", (activity.board.items.singleOrNull() as? TextItem)?.text)
    }

    @Test
    fun `the board moving while writing is read still places the text where it was written`() {
        activity.toolbar.text.performClick()
        write("TEA")
        val viewport = activity.boardView.controller.viewport
        val camera = activity.board.camera
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(java.time.Duration.ofMillis(1100)) // the pause passes and reading starts
        activity.board.camera = camera.copy(zoomLog2 = 1.0, rotation = 0.5) // the board moves meanwhile
        repeat(200) {
            looper.idle()
            if (activity.board.items.any { it is TextItem }) return@repeat
            Thread.sleep(25)
        }
        val text = activity.board.items.singleOrNull() as? TextItem
        assertEquals("TEA", text?.text)
        val placement = Placement.of(text!!, camera, viewport)
        assertEquals(viewport.centerX - 100, placement.x, 6.0)
    }

    /** Window position of a view's centre, offset by (dx, dy) dp. */
    private fun near(view: View, dx: Float = 0f, dy: Float = 0f): Pair<Float, Float> {
        val at = IntArray(2).also(view::getLocationInWindow)
        val d = view.resources.displayMetrics.density
        return (at[0] + view.width / 2f + dx * d) to (at[1] + view.height / 2f + dy * d)
    }

    /** A real tap through the window; a button's click arrives a moment later, as on a phone. */
    private fun tapWindow(point: Pair<Float, Float>) {
        Touch(activity.window.decorView).stroke(point)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `swiping up from the bottom edge, the system's home gesture, never draws`() {
        activity.toggleButton.performClick() // tools hidden: the board reaches the bottom edge
        val h = activity.boardView.height.toFloat()
        Touch(activity.window.decorView).stroke(180f to h - 2f, 180f to h - 80f, 180f to h - 300f)
        assertTrue(activity.board.items.isEmpty())
        val d = activity.resources.displayMetrics.density
        Touch(activity.window.decorView).stroke(180f to h - 60f * d, 180f to h - 300f)
        assertEquals("a stroke starting a little higher draws", 1, activity.board.items.size)
    }

    @Test
    fun `a tap just off a toolbar button presses it instead of drawing`() {
        drawSomething()
        val undo = activity.toolbar.undo
        tapWindow(near(undo, dy = -(undo.height / undo.resources.displayMetrics.density) / 2 - 8f)) // 8dp above it
        assertTrue("undo was pressed", activity.board.items.isEmpty())
        tapWindow(near(activity.toolbar.hand, dx = -2f, dy = 22f)) // below it, on the toolbar's edge
        assertEquals(Tool.PAN, activity.board.tool)
        assertTrue("no dots", activity.board.items.isEmpty())
    }

    @Test
    fun `a tap in a gap of the toolbar presses the nearest button`() {
        val text = activity.toolbar.text
        val firstSwatch = activity.toolbar.swatches[0]
        val gapX = (IntArray(2).also(text::getLocationInWindow)[0] + text.width + 2f)
        val y = near(text).second
        tapWindow(gapX to y)
        assertEquals(Tool.TEXT, activity.board.tool)
        assertTrue(activity.board.items.isEmpty())
        val betweenX = (IntArray(2).also(firstSwatch::getLocationInWindow)[0] - 2f)
        tapWindow(betweenX + 4f + firstSwatch.width / 2f to y)
        assertEquals(Chalk.colors[0], activity.board.color)
    }

    @Test
    fun `a tap just off the home button goes home instead of drawing`() {
        activity.board.camera = Camera(zoomLog2 = 3.0)
        tapWindow(near(activity.homeButton, dx = -32f))
        assertEquals(Camera(), activity.board.camera)
        assertTrue(activity.board.items.isEmpty())
    }

    @Test
    fun `away from the buttons a tap still draws a dot`() {
        tapWindow(near(activity.toolbar.swatches[4], dy = -80f))
        assertEquals(1, activity.board.items.size)
    }

    @Test
    fun `a pinch whose second finger lands near the toolbar still zooms`() {
        drawSomething()
        val touch = Touch(activity.window.decorView)
        val undo = activity.toolbar.undo
        val (ux, uy) = near(undo, dy = -(undo.height / undo.resources.displayMetrics.density) / 2 - 8f)
        touch.down(0, 180f, 300f)
        touch.down(1, ux, uy)
        for (i in 1..8) touch.move(0 to (180f to 300f - 20f * i), 1 to (ux to uy))
        touch.up(1)
        touch.up(0)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("zoomed", activity.board.camera.zoomLog2 != 0.0)
        assertEquals("undo was not pressed", 1, activity.board.items.size)
    }
}
