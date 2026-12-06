package io.github.kayfgit.blackboard

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardTest {
    private fun stroke() = StrokeBuilder(0, Camera(), Viewport(10, 10), 1f, 1.0, 1.0).build()

    @Test
    fun `undo takes back the strokes newest first`() {
        val board = Board()
        val first = stroke()
        val second = stroke()
        board.strokes += first
        board.strokes += second
        assertTrue(board.canUndo)
        assertTrue(board.undo())
        assertEquals(listOf(first), board.strokes)
        assertTrue(board.undo())
        assertTrue(board.strokes.isEmpty())
        assertFalse(board.canUndo)
    }

    @Test
    fun `undo with nothing drawn does nothing`() {
        val board = Board()
        assertFalse(board.undo())
        assertTrue(board.strokes.isEmpty())
    }

    @Test
    fun `undo also takes back erasing`() {
        val board = Board()
        board.strokes += stroke()
        val eraser = StrokeBuilder(Chalk.BLACK, Camera(), Viewport(10, 10), 1f, 1.0, 1.0).build()
        board.strokes += eraser
        board.undo()
        assertEquals(1, board.strokes.size)
        assertFalse(board.strokes.contains(eraser))
    }

    @Test
    fun `home goes back to the origin, unzoomed and upright`() {
        val board = Board()
        board.camera = Camera(BigDecimal("1e300"), BigDecimal("-42.5"), -5000.0, 2.0)
        val strokes = board.strokes
        board.goHome()
        assertEquals(Camera(), board.camera)
        assertEquals(
            WorldPoint(BigDecimal.ZERO, BigDecimal.ZERO),
            board.camera.screenToWorld(50.0, 50.0, Viewport(100, 100)),
        )
        assertSame("going home does not touch the drawing", strokes, board.strokes)
    }

    @Test
    fun `starts drawing with white chalk and the tools shown`() {
        val board = Board()
        assertEquals(Tool.DRAW, board.tool)
        assertEquals(Chalk.colors.first(), board.color)
        assertTrue(board.toolsVisible)
    }

    @Test
    fun `every chalk has a spoken name`() {
        assertEquals(Chalk.colors.size, Chalk.names.size)
        assertEquals(Chalk.BLACK, Chalk.colors.last())
    }
}
