package io.github.kayfgit.blackboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.window.OnBackInvokedCallback
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp")
class WelcomeTest {
    private val open = ArrayList<ActivityController<MainActivity>>()

    private fun launch(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).setup().also {
        open += it
    }.get()

    @After
    fun tearDown() {
        open.forEach { it.pause().stop().destroy() }
        MainActivity.waitForSaves()
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))

    private fun welcomed(activity: MainActivity) = activity.getSharedPreferences(
        MainActivity.PREFERENCES,
        Context.MODE_PRIVATE,
    ).getBoolean(MainActivity.WELCOMED, false)

    private fun centerOf(view: View, inside: View): Pair<Float, Float> {
        val a = IntArray(2).also(view::getLocationInWindow)
        val b = IntArray(2).also(inside::getLocationInWindow)
        return (a[0] - b[0] + view.width / 2f) to (a[1] - b[1] + view.height / 2f)
    }

    private fun lit(welcome: WelcomeView, view: View): Boolean {
        val (x, y) = centerOf(view, welcome)
        return welcome.spotlights().any { it.contains(x, y) }
    }

    @Test
    fun `the first launch opens with the welcome over the board`() {
        val activity = launch()
        settle()
        val welcome = activity.welcome!!
        assertTrue(welcome.isShown)
        assertEquals(0, welcome.step)
        assertEquals("Welcome to Blackboard", welcome.title.text.toString())
        assertTrue(welcome.body.text.contains("stays on this phone"))
    }

    @Test
    fun `Next walks through every feature and Start drawing ends it for good`() {
        val activity = launch()
        val welcome = activity.welcome!!
        val titles = mutableListOf(welcome.title.text.toString())
        repeat(4) {
            welcome.next.performClick()
            settle()
            titles += welcome.title.text.toString()
        }
        assertEquals(
            listOf(
                "Welcome to Blackboard",
                "Pick a chalk and draw",
                "Move, zoom and turn",
                "Hand and text",
                "Undo, home and hide",
            ),
            titles,
        )
        assertEquals("Start drawing", welcome.next.text.toString())
        assertFalse("no Skip on the last step", welcome.skip.isShown)
        welcome.next.performClick()
        settle()
        assertNull(activity.welcome)
        assertNull("it fades away and leaves the screen", welcome.parent)
        assertTrue(welcomed(activity))
        open.single().pause().stop().destroy()
        open.clear()
        assertNull("never again", launch().welcome)
    }

    @Test
    fun `Skip ends it at any step, for good`() {
        val activity = launch()
        activity.welcome!!.next.performClick()
        settle()
        activity.welcome!!.skip.performClick()
        settle()
        assertNull(activity.welcome)
        assertTrue(welcomed(activity))
    }

    /** The top back callback of the activity's window: what the system calls for a back gesture. */
    private fun topBackCallback(activity: MainActivity): OnBackInvokedCallback? {
        val viewRoot = View::class.java.getMethod("getViewRootImpl").invoke(activity.window.decorView)!!
        val dispatcher = viewRoot.javaClass.getMethod("getOnBackInvokedDispatcher").invoke(viewRoot)!!
        return dispatcher.javaClass.getMethod("getTopCallback").invoke(dispatcher) as OnBackInvokedCallback?
    }

    @Test
    fun `Back ends it`() {
        // Robolectric doesn't read android:enableOnBackInvokedCallback from the manifest; set it as
        // Android 13+ does, so the system's back gesture goes to the app's callbacks.
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
        android.content.pm.ApplicationInfo::class.java.getMethod("setEnableOnBackInvokedCallback", Boolean::class.java)
            .invoke(app.applicationInfo, true)
        val activity = launch()
        activity.welcome!!.next()
        val back = topBackCallback(activity)!!
        back.onBackInvoked()
        settle()
        assertNull(activity.welcome)
        assertTrue(welcomed(activity))
        assertFalse("Back closed the welcome, not the app", activity.isFinishing)
        assertFalse("afterwards Back works as usual", topBackCallback(activity) === back)
    }

    @Test
    @Config(sdk = [32])
    fun `Back ends it on older Android too`() {
        val activity = launch()
        @Suppress("DEPRECATION")
        activity.onBackPressed()
        settle()
        assertNull(activity.welcome)
        assertFalse("Back closed the welcome, not the app", activity.isFinishing)
        @Suppress("DEPRECATION")
        activity.onBackPressed()
        assertTrue("then Back leaves as usual", activity.isFinishing)
    }

    @Test
    fun `a tap outside the card goes on, and never draws`() {
        val activity = launch()
        settle()
        val root = activity.window.decorView
        Touch(root).stroke(100f to 100f) // a short tap high on the screen
        settle()
        assertEquals(1, activity.welcome!!.step)
        Touch(root).stroke(40f to 60f, 200f to 90f, 300f to 140f) // a drag
        assertTrue("the board got nothing", activity.board.items.isEmpty())
    }

    @Test
    fun `after the welcome a finger draws again`() {
        val activity = launch()
        activity.welcome!!.skip.performClick()
        settle()
        Touch(activity.window.decorView).stroke(40f to 60f, 200f to 90f, 300f to 140f)
        assertEquals(1, activity.board.items.size)
    }

    @Test
    fun `each step lights up the buttons it talks about`() {
        val activity = launch()
        val welcome = activity.welcome!!
        settle()
        assertTrue("nothing lit on the first step", welcome.spotlights().isEmpty())
        welcome.next()
        settle()
        assertTrue(activity.toolbar.swatches.all { lit(welcome, it) })
        assertFalse(lit(welcome, activity.toolbar.hand))
        welcome.next()
        settle()
        assertTrue(welcome.spotlights().isEmpty())
        welcome.next()
        settle()
        assertTrue(lit(welcome, activity.toolbar.hand))
        assertTrue(lit(welcome, activity.toolbar.text))
        assertFalse(lit(welcome, activity.toolbar.swatches[0]))
        welcome.next()
        settle()
        assertTrue(lit(welcome, activity.toolbar.undo))
        assertTrue(lit(welcome, activity.homeButton))
        assertTrue(lit(welcome, activity.toggleButton))
        assertFalse(lit(welcome, activity.toolbar.swatches[4]))
    }

    @Test
    fun `the tools are shown for the welcome even if they were hidden`() {
        val first = launch()
        first.welcome!!.skip.performClick()
        first.toggleButton.performClick()
        open.single().pause().stop().destroy()
        open.clear()
        first.getSharedPreferences(MainActivity.PREFERENCES, Context.MODE_PRIVATE).edit()
            .putBoolean(MainActivity.WELCOMED, false).commit()
        val again = launch()
        assertNotNull(again.welcome)
        assertTrue(again.toolbar.isShown)
    }

    @Test
    fun `every step has its little chalk picture`() {
        val activity = launch()
        val welcome = activity.welcome!!
        for (i in 0..4) {
            settle()
            val art = welcome.art
            val bitmap = Bitmap.createBitmap(art.width, art.height, Bitmap.Config.ARGB_8888)
            art.draw(Canvas(bitmap))
            val pixels = IntArray(bitmap.width * bitmap.height).also {
                bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            }
            assertTrue("step $i draws something", pixels.count { (it ushr 24) > 0 } > 500)
            welcome.next()
        }
    }

    @Test
    fun `screen readers stay in the welcome and hear its buttons as buttons`() {
        val activity = launch()
        val welcome = activity.welcome!!
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, activity.boardView.importantForAccessibility)
        for (button in listOf(welcome.next, welcome.skip)) {
            val info = button.createAccessibilityNodeInfo()
            assertEquals(Button::class.java.name, info.className)
            assertTrue(info.actionList.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK))
        }
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, (welcome.title.parent as View).accessibilityLiveRegion)
        welcome.skip.performClick()
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO, activity.boardView.importantForAccessibility)
        assertSame(null, activity.welcome)
    }
}
