package io.github.kayfgit.blackboard

import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainActivityTest {
    private val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    private val activity get() = controller.get()

    @Test
    fun `opens straight onto a black board with only the colors on top`() {
        assertTrue(activity.boardView.isShown)
        assertTrue(activity.palette.isShown)
        assertNull("no action bar or menu", activity.actionBar)
        assertEquals(Color.BLACK, (activity.window.decorView.background as ColorDrawable).color)
    }

    @Test
    fun `picking a color sets the chalk`() {
        activity.palette.select(2)
        assertEquals(Chalk.colors[2], activity.board.color)
    }

    @Test
    fun `asks for no permissions at all, so it cannot go online`() {
        val info = activity.packageManager.getPackageInfo(activity.packageName, PackageManager.GET_PERMISSIONS)
        assertTrue(info.requestedPermissions.isNullOrEmpty())
    }

    @Test
    fun `turning the phone keeps the drawing`() {
        val board = activity.board
        board.strokes += StrokeBuilder(0, board.camera, Viewport(100, 100), 2f, 10.0, 10.0).build()
        val configChanges = activity.packageManager.getActivityInfo(activity.componentName, 0).configChanges
        assertTrue(configChanges and android.content.pm.ActivityInfo.CONFIG_ORIENTATION != 0)
        assertTrue(configChanges and android.content.pm.ActivityInfo.CONFIG_SCREEN_SIZE != 0)
    }

    @Test
    fun `the drawing survives the activity being recreated`() {
        val board = activity.board
        board.strokes += StrokeBuilder(0, board.camera, Viewport(100, 100), 2f, 10.0, 10.0).build()
        controller.recreate()
        assertSame(board, controller.get().board)
        assertEquals(1, controller.get().board.strokes.size)
    }
}
