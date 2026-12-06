package io.github.kayfgit.blackboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BoardControllerTest {
    private lateinit var board: Board
    private lateinit var controller: BoardController
    private var changes = 0

    @Before
    fun setUp() {
        board = Board()
        controller = BoardController(board).apply {
            viewport = Viewport(1000, 2000)
            onChanged = { changes++ }
        }
    }

    private fun move(vararg moves: Pair<Int, ScreenPoint>) = controller.pointersMoved(moves.toMap())

    private fun p(x: Double, y: Double) = ScreenPoint(x, y)

    @Test
    fun `one finger draws with the chalk in hand`() {
        board.color = Chalk.colors[3]
        controller.pointerDown(0, 100.0, 100.0, 0)
        assertTrue(controller.isDrawing)
        move(0 to p(150.0, 100.0))
        move(0 to p(200.0, 150.0))
        assertEquals(3, controller.currentStroke!!.pointCount)
        assertTrue(board.items.isEmpty())
        controller.pointerUp(0)
        assertEquals(1, board.items.size)
        assertEquals(Chalk.colors[3], (board.items[0] as Stroke).color)
        assertEquals(3, (board.items[0] as Stroke).pointCount)
        assertNull(controller.currentStroke)
        assertTrue(changes > 0)
    }

    @Test
    fun `a tap leaves a dot`() {
        controller.pointerDown(0, 100.0, 100.0, 0)
        controller.pointerUp(0)
        assertEquals(1, board.items.size)
        assertEquals(1, (board.items[0] as Stroke).pointCount)
    }

    @Test
    fun `picking another color affects the next stroke only`() {
        controller.pointerDown(0, 100.0, 100.0, 0)
        board.color = Chalk.colors[2]
        controller.pointerUp(0)
        controller.pointerDown(0, 300.0, 300.0, 1000)
        controller.pointerUp(0)
        assertEquals(Chalk.colors[0], (board.items[0] as Stroke).color)
        assertEquals(Chalk.colors[2], (board.items[1] as Stroke).color)
    }

    @Test
    fun `pinching zooms and does not draw`() {
        controller.pointerDown(0, 400.0, 1000.0, 0)
        controller.pointerDown(1, 600.0, 1000.0, 40)
        assertFalse(controller.isDrawing)
        move(0 to p(300.0, 1000.0), 1 to p(700.0, 1000.0))
        controller.pointerUp(1)
        controller.pointerUp(0)
        assertTrue(board.items.isEmpty())
        assertEquals(1.0, board.camera.zoomLog2, 1e-9)
    }

    @Test
    fun `twisting rotates`() {
        controller.pointerDown(0, 400.0, 1000.0, 0)
        controller.pointerDown(1, 600.0, 1000.0, 10)
        move(0 to p(500.0, 900.0), 1 to p(500.0, 1100.0))
        assertEquals(Math.PI / 2, board.camera.rotation, 1e-9)
        assertEquals(0.0, board.camera.zoomLog2, 1e-9)
    }

    @Test
    fun `a long stroke survives a second finger landing`() {
        controller.pointerDown(0, 100.0, 100.0, 0)
        move(0 to p(300.0, 100.0))
        controller.pointerDown(1, 500.0, 500.0, 1000)
        assertEquals(1, board.items.size)
        assertFalse(controller.isDrawing)
    }

    @Test
    fun `the remaining finger after a gesture does not draw`() {
        controller.pointerDown(0, 400.0, 1000.0, 0)
        controller.pointerDown(1, 600.0, 1000.0, 10)
        controller.pointerUp(1)
        move(0 to p(100.0, 100.0))
        move(0 to p(50.0, 300.0))
        assertNull(controller.currentStroke)
        controller.pointerUp(0)
        assertTrue(board.items.isEmpty())
        // ...but the next touch draws again.
        controller.pointerDown(0, 10.0, 10.0, 5000)
        assertNotNull(controller.currentStroke)
    }

    @Test
    fun `putting the second finger back resumes the gesture`() {
        controller.pointerDown(0, 400.0, 1000.0, 0)
        controller.pointerDown(1, 600.0, 1000.0, 10)
        controller.pointerUp(1)
        controller.pointerDown(2, 600.0, 1000.0, 500)
        move(0 to p(300.0, 1000.0), 2 to p(700.0, 1000.0))
        assertEquals(1.0, board.camera.zoomLog2, 1e-9)
    }

    @Test
    fun `a third finger is ignored`() {
        controller.pointerDown(0, 400.0, 1000.0, 0)
        controller.pointerDown(1, 600.0, 1000.0, 10)
        controller.pointerDown(2, 900.0, 100.0, 20)
        move(2 to p(10.0, 10.0))
        assertEquals(Camera(), board.camera)
    }

    @Test
    fun `a cancelled touch leaves nothing behind`() {
        controller.pointerDown(0, 100.0, 100.0, 0)
        move(0 to p(300.0, 100.0))
        controller.cancel()
        assertTrue(board.items.isEmpty())
        assertNull(controller.currentStroke)
    }

    @Test
    fun `strokes drawn on a zoomed and turned board stay put when it moves back`() {
        board.camera = Camera(zoomLog2 = 50.0, rotation = 1.0)
        controller.pointerDown(0, 500.0, 1000.0, 0)
        move(0 to p(600.0, 1000.0))
        controller.pointerUp(0)
        val stroke = (board.items.single() as Stroke)
        val placement = Placement.of(stroke, board.camera, controller.viewport)
        assertEquals(600.0, placement.mapX(stroke.points[2].toDouble(), stroke.points[3].toDouble()), 1e-3)
        assertEquals(1000.0, placement.mapY(stroke.points[2].toDouble(), stroke.points[3].toDouble()), 1e-3)
        assertEquals(Math.pow(2.0, -50.0), Placement.of(stroke, Camera(), controller.viewport).ratio, 1e-30)
    }

    @Test
    fun `with the hand one finger moves the board instead of drawing`() {
        board.tool = Tool.PAN
        val grabbed = board.camera.screenToWorld(300.0, 400.0, controller.viewport)
        controller.pointerDown(0, 300.0, 400.0, 0)
        assertFalse(controller.isDrawing)
        move(0 to p(350.0, 500.0))
        move(0 to p(420.0, 650.0))
        assertNull(controller.currentStroke)
        controller.pointerUp(0)
        assertTrue(board.items.isEmpty())
        // The point that was grabbed followed the finger.
        val now = board.camera.worldToScreen(grabbed, controller.viewport)
        assertEquals(420.0, now.x, 1e-6)
        assertEquals(650.0, now.y, 1e-6)
        assertEquals(0.0, board.camera.zoomLog2, 0.0)
    }

    @Test
    fun `with the hand a tap leaves nothing`() {
        board.tool = Tool.PAN
        controller.pointerDown(0, 300.0, 400.0, 0)
        controller.pointerUp(0)
        assertTrue(board.items.isEmpty())
        assertEquals(Camera(), board.camera)
    }

    @Test
    fun `with the hand two fingers still zoom and rotate`() {
        board.tool = Tool.PAN
        controller.pointerDown(0, 400.0, 1000.0, 0)
        controller.pointerDown(1, 600.0, 1000.0, 5)
        move(0 to p(300.0, 1000.0), 1 to p(700.0, 1000.0))
        assertEquals(1.0, board.camera.zoomLog2, 1e-9)
    }

    @Test
    fun `the hand panning works on a zoomed and turned board`() {
        board.tool = Tool.PAN
        board.camera = Camera(zoomLog2 = 3000.0, rotation = 2.0)
        val grabbed = board.camera.screenToWorld(100.0, 100.0, controller.viewport)
        controller.pointerDown(0, 100.0, 100.0, 0)
        move(0 to p(900.0, 1800.0))
        val now = board.camera.worldToScreen(grabbed, controller.viewport)
        assertEquals(900.0, now.x, 1e-6)
        assertEquals(1800.0, now.y, 1e-6)
    }

    @Test
    fun `switching back from the hand draws again`() {
        board.tool = Tool.PAN
        controller.pointerDown(0, 100.0, 100.0, 0)
        controller.pointerUp(0)
        board.tool = Tool.DRAW
        controller.pointerDown(0, 100.0, 100.0, 1000)
        controller.pointerUp(0)
        assertEquals(1, board.items.size)
    }

    @Test
    fun `strokes use the board's thickness at the moment they start`() {
        controller.density = 2f
        board.thickness = 6f
        controller.pointerDown(0, 100.0, 100.0, 0)
        board.thickness = 1f
        controller.pointerUp(0)
        assertEquals(12f, (board.items.single() as Stroke).halfWidth, 0f)
    }

    @Test
    fun `with the text tool a tap asks for typing and leaves no dot`() {
        board.tool = Tool.TEXT
        var tapped: ScreenPoint? = null
        controller.onTextTap = { x, y -> tapped = p(x, y) }
        controller.pointerDown(0, 300.0, 400.0, 0)
        move(0 to p(302.0, 401.0))
        controller.pointerUp(0, 120)
        assertEquals(p(300.0, 400.0), tapped)
        assertTrue(board.items.isEmpty())
    }

    @Test
    fun `with the text tool writing becomes pending handwriting`() {
        board.tool = Tool.TEXT
        var written = 0
        controller.onHandwriting = { written++ }
        controller.pointerDown(0, 100.0, 100.0, 0)
        move(0 to p(100.0, 160.0))
        controller.pointerUp(0, 200)
        assertEquals(1, written)
        assertEquals(1, board.items.size)
        assertEquals(board.items, controller.pendingHandwriting)
    }

    @Test
    fun `a tap right next to fresh handwriting is a dot, like on an i`() {
        board.tool = Tool.TEXT
        var tapped = false
        controller.onTextTap = { _, _ -> tapped = true }
        controller.pointerDown(0, 100.0, 120.0, 0)
        move(0 to p(100.0, 160.0))
        controller.pointerUp(0, 200)
        controller.pointerDown(0, 100.0, 100.0, 400)
        controller.pointerUp(0, 450)
        assertFalse(tapped)
        assertEquals(2, controller.pendingHandwriting.size)
        // Far away it is a tap again.
        controller.pointerDown(0, 800.0, 1500.0, 900)
        controller.pointerUp(0, 950)
        assertTrue(tapped)
    }

    @Test
    fun `handwriting that is taken is forgotten, and undone strokes are not pending`() {
        board.tool = Tool.TEXT
        controller.pointerDown(0, 100.0, 100.0, 0)
        move(0 to p(100.0, 160.0))
        controller.pointerUp(0, 200)
        controller.pointerDown(0, 140.0, 100.0, 300)
        move(0 to p(140.0, 160.0))
        controller.pointerUp(0, 500)
        board.undo()
        assertEquals(1, controller.pendingHandwriting.size)
        assertEquals(1, controller.takeHandwriting().size)
        assertTrue(controller.pendingHandwriting.isEmpty())
    }

    @Test
    fun `a touch starting tells the listener so recognition can wait`() {
        var started = 0
        controller.onTouchStarted = { started++ }
        controller.pointerDown(0, 1.0, 1.0, 0)
        controller.pointerDown(1, 50.0, 1.0, 10)
        assertEquals(1, started)
    }

    @Test
    fun `it says when the last finger leaves, or the system takes the touch away`() {
        var ended = 0
        controller.onTouchEnded = { ended++ }
        controller.pointerDown(0, 10.0, 10.0, 0)
        controller.pointerDown(1, 50.0, 50.0, 10)
        assertTrue(controller.isTouched)
        controller.pointerUp(1, 20)
        assertEquals("one finger is still down", 0, ended)
        controller.pointerUp(0, 30)
        assertEquals(1, ended)
        assertFalse(controller.isTouched)
        controller.pointerDown(0, 10.0, 10.0, 40)
        controller.cancel()
        assertEquals(2, ended)
    }
}
