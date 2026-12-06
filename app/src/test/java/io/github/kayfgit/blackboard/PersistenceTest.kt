package io.github.kayfgit.blackboard

import android.os.Looper
import android.view.inputmethod.EditorInfo
import java.io.File
import java.math.BigDecimal
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController

/** The board is kept on the phone: leaving the app and coming back finds it as it was. */
@RunWith(RobolectricTestRunner::class)
class PersistenceTest {
    private val open = ArrayList<ActivityController<MainActivity>>()

    private fun launch(): MainActivity {
        // Someone who has already been through the welcome (WelcomeTest covers it).
        androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences(MainActivity.PREFERENCES, android.content.Context.MODE_PRIVATE)
            .edit().putBoolean(MainActivity.WELCOMED, true).commit()
        return Robolectric.buildActivity(MainActivity::class.java).setup().also { open += it }.get()
    }

    /** Leaves the app the way Android does, then waits for the save to land. */
    private fun leave(activity: MainActivity) {
        open.single { it.get() === activity }.pause().stop().destroy()
        open.removeIf { it.get() === activity }
        MainActivity.waitForSaves()
    }

    @After
    fun tearDown() {
        open.forEach { it.pause().stop().destroy() }
        MainActivity.waitForSaves()
    }

    private fun file(activity: MainActivity) = File(activity.filesDir, MainActivity.BOARD_FILE)

    @Test
    fun `a new install opens on an empty board`() {
        val activity = launch()
        assertTrue(activity.board.items.isEmpty())
        assertFalse(file(activity).exists())
    }

    @Test
    fun `leaving and coming back keeps the drawing, the view and the chalk`() {
        val first = launch()
        first.toolbar.swatches[4].performClick()
        first.board.thickness = 6f
        Touch(first.boardView).stroke(50f to 50f, 150f to 80f, 200f to 160f)
        first.toolbar.text.performClick()
        Touch(first.boardView).stroke(100f to 300f)
        first.editor.view!!.setText("Remember me")
        first.editor.view!!.onEditorAction(EditorInfo.IME_ACTION_DONE)
        first.board.camera = Camera(BigDecimal("123.5"), BigDecimal("-0.25"), 37.5, 1.0)
        first.toggleButton.performClick() // hide the tools
        leave(first)

        val again = launch()
        assertEquals(2, again.board.items.size)
        val stroke = again.board.items[0] as Stroke
        assertEquals(Chalk.colors[4], stroke.color)
        assertEquals(3, stroke.pointCount)
        assertEquals("Remember me", (again.board.items[1] as TextItem).text)
        assertEquals(Camera(BigDecimal("123.5"), BigDecimal("-0.25"), 37.5, 1.0), again.board.camera)
        assertEquals(Chalk.colors[4], again.board.color)
        assertEquals(6f, again.board.thickness, 0f)
        assertFalse(again.board.toolsVisible)
        assertFalse(again.toolbar.isShown)
        assertTrue(again.toolbar.swatches[4].isSelected)
    }

    @Test
    fun `undo still works after coming back`() {
        val first = launch()
        Touch(first.boardView).stroke(50f to 50f, 150f to 80f)
        Touch(first.boardView).stroke(60f to 200f, 160f to 220f)
        leave(first)
        val again = launch()
        assertTrue(again.toolbar.undo.isEnabled)
        again.toolbar.undo.performClick()
        again.toolbar.undo.performClick()
        assertTrue(again.board.items.isEmpty())
        assertFalse(again.toolbar.undo.isEnabled)
    }

    @Test
    fun `drawing is saved shortly after, even without leaving`() {
        val first = launch()
        Touch(first.boardView).stroke(50f to 50f, 150f to 80f)
        assertFalse("not on every stroke", file(first).exists())
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(MainActivity.SAVE_AFTER_MS + 100))
        MainActivity.waitForSaves()
        // As if Android had killed the app without warning: read what is on disk.
        val saved = BoardFile(file(first)).load()!!
        assertEquals(1, saved.items.size)
    }

    @Test
    fun `undoing everything is saved too`() {
        val first = launch()
        Touch(first.boardView).stroke(50f to 50f, 150f to 80f)
        first.toolbar.undo.performClick()
        leave(first)
        assertTrue(launch().board.items.isEmpty())
    }

    @Test
    fun `an unreadable save is kept aside and the app still opens`() {
        val first = launch()
        leave(first)
        val bad = file(first).apply { writeText("not a board") }
        val again = launch()
        assertTrue(again.board.items.isEmpty())
        val aside = again.filesDir.listFiles()!!.filter { it.name.startsWith("board-unreadable-") }
        assertEquals(1, aside.size)
        assertEquals("not a board", aside.single().readText())
        Touch(again.boardView).stroke(50f to 50f, 150f to 80f)
        leave(again)
        assertTrue("the old file is never overwritten", aside.single().exists())
        assertEquals(1, BoardFile(bad).load()!!.items.size)
    }

    @Test
    fun `the board lives in the app's private storage`() {
        val first = launch()
        Touch(first.boardView).stroke(50f to 50f, 150f to 80f)
        leave(first)
        val saved = file(first)
        assertTrue(saved.exists())
        assertTrue(saved.canonicalPath.startsWith(first.applicationInfo.dataDir))
    }
}
