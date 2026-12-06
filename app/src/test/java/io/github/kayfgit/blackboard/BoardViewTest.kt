package io.github.kayfgit.blackboard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Renders the real view with Android's graphics stack and checks the pixels. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BoardViewTest {
    private lateinit var view: BoardView
    private lateinit var touch: Touch
    private val white = Chalk.colors[0]
    private val yellow = Chalk.colors[1]

    @Before
    fun setUp() {
        view = BoardView(ApplicationProvider.getApplicationContext(), Board())
        view.measure(
            View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, W, H)
        touch = Touch(view)
    }

    private fun render(): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }

    private fun Bitmap.at(x: Int, y: Int) = getPixel(x, y) or 0xFF000000.toInt()

    private fun Bitmap.count(color: Int): Int {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        return pixels.count { it == color }
    }

    /** A horizontal line through the middle, from x = 100 to x = 300. */
    private fun drawMiddleLine() = touch.stroke(100f to 200f, 150f to 200f, 200f to 200f, 250f to 200f, 300f to 200f)

    @Test
    fun `the board starts empty and black`() {
        val bitmap = render()
        assertEquals(W * H, bitmap.count(Color.BLACK))
    }

    @Test
    fun `a finger draws chalk where it moves`() {
        drawMiddleLine()
        val bitmap = render()
        assertEquals(white, bitmap.at(200, 200))
        assertEquals(white, bitmap.at(110, 200))
        assertEquals(Color.BLACK, bitmap.at(200, 220))
        assertEquals(Color.BLACK, bitmap.at(50, 200))
    }

    @Test
    fun `a tap leaves a dot`() {
        touch.stroke(50f to 60f)
        val bitmap = render()
        assertEquals(white, bitmap.at(50, 60))
        assertEquals(Color.BLACK, bitmap.at(50, 80))
    }

    @Test
    fun `the chosen color is used`() {
        view.board.color = yellow
        drawMiddleLine()
        assertEquals(yellow, render().at(200, 200))
    }

    @Test
    fun `the black chalk erases`() {
        drawMiddleLine()
        view.board.color = Color.BLACK
        touch.stroke(200f to 150f, 200f to 200f, 200f to 250f)
        val bitmap = render()
        assertEquals(Color.BLACK, bitmap.at(200, 200))
        assertEquals(white, bitmap.at(120, 200))
    }

    @Test
    fun `the drawing shows while the finger is still down`() {
        touch.down(0, 100f, 100f)
        touch.move(0 to (300f to 100f))
        assertEquals(white, render().at(200, 100))
    }

    @Test
    fun `undo wipes the last stroke off the screen`() {
        drawMiddleLine()
        view.board.color = yellow
        touch.stroke(200f to 100f, 200f to 300f)
        view.board.undo()
        val bitmap = render()
        assertEquals(white, bitmap.at(200, 200))
        assertEquals(Color.BLACK, bitmap.at(200, 120))
        view.board.undo()
        assertEquals(W * H, render().count(Color.BLACK))
    }

    @Test
    fun `with the hand a finger drags the drawing instead of drawing`() {
        drawMiddleLine()
        view.board.tool = Tool.PAN
        touch.stroke(200f to 200f, 200f to 250f, 200f to 300f)
        val moved = render()
        assertEquals(1, view.board.strokes.size)
        assertEquals(white, moved.at(200, 300))
        assertEquals(Color.BLACK, moved.at(200, 200))
    }

    @Test
    fun `home brings a far-away drawing back into view`() {
        drawMiddleLine()
        view.board.camera = Camera(BigDecimal("1e50"), BigDecimal("1e50"), -30.0, 1.0)
        assertEquals(W * H, render().count(Color.BLACK))
        view.board.goHome()
        assertEquals(white, render().at(200, 200))
    }

    @Test
    fun `pinching zooms the drawing`() {
        drawMiddleLine()
        val thinWhite = render().count(white)
        // Spread two fingers around the middle to 4x their distance.
        touch.twoFingers(180f to 200f, 220f to 200f, 120f to 200f, 280f to 200f)
        val zoomed = render()
        assertEquals(2.0, view.board.camera.zoomLog2, 1e-3)
        assertEquals(white, zoomed.at(200, 207)) // 4x thicker now
        assertTrue(zoomed.count(white) > thinWhite)
        assertEquals(1, view.board.strokes.size)
    }

    @Test
    fun `twisting rotates the drawing`() {
        drawMiddleLine()
        touch.twoFingers(150f to 200f, 250f to 200f, 200f to 150f, 200f to 250f)
        val turned = render()
        assertEquals(Math.PI / 2, view.board.camera.rotation, 1e-3)
        assertEquals(white, turned.at(200, 120))
        assertEquals(white, turned.at(200, 280))
        assertEquals(Color.BLACK, turned.at(120, 200))
    }

    @Test
    fun `dragging two fingers moves the drawing`() {
        drawMiddleLine()
        touch.twoFingers(150f to 300f, 250f to 300f, 150f to 350f, 250f to 350f)
        val moved = render()
        assertEquals(white, moved.at(200, 250))
        assertEquals(Color.BLACK, moved.at(200, 200))
    }

    @Test
    fun `zoomed in a trillion times into a line the screen is all chalk`() {
        drawMiddleLine()
        view.board.camera =
            view.board.camera.withWorldPointAt(
                view.board.camera.screenToWorld(200.0, 200.0, Viewport(W, H)),
                200.0,
                200.0,
                Viewport(W, H),
            )
                .copy(zoomLog2 = 40.0)
        assertEquals(W * H, render().count(white))
    }

    @Test
    fun `zoomed in a trillion times onto the edge of a line half the screen is chalk`() {
        drawMiddleLine()
        val halfWidth = view.controller.halfWidth.toDouble()
        val edge = view.board.camera.screenToWorld(200.0, 200.0 - halfWidth, Viewport(W, H))
        view.board.camera = Camera(edge.x, edge.y, 40.0, 0.0)
        val bitmap = render()
        assertEquals(Color.BLACK, bitmap.at(200, 50))
        assertEquals(white, bitmap.at(200, 350))
        assertEquals(white, bitmap.at(10, 390))
        assertEquals(Color.BLACK, bitmap.at(390, 10))
    }

    @Test
    fun `zoomed far out the drawing becomes too small to see`() {
        drawMiddleLine()
        view.board.camera = view.board.camera.copy(zoomLog2 = -40.0)
        assertEquals(W * H, render().count(Color.BLACK))
    }

    @Test
    fun `drawings made 2^5000 times zoomed in reappear exactly when zoomed back`() {
        val deep = Camera(BigDecimal("0.25"), BigDecimal("-0.5"), 5000.0, 0.4)
        view.board.camera = deep
        drawMiddleLine()
        assertEquals(white, render().at(200, 200))

        view.board.camera = Camera()
        assertEquals(W * H, render().count(Color.BLACK))

        view.board.camera = deep
        val bitmap = render()
        assertEquals(white, bitmap.at(200, 200))
        assertEquals(Color.BLACK, bitmap.at(200, 220))
    }

    private companion object {
        const val W = 400
        const val H = 400
    }
}
