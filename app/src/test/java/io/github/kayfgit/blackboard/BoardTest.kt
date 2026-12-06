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
        board.add(first)
        board.add(second)
        assertTrue(board.canUndo)
        assertTrue(board.undo())
        assertEquals(listOf(first), board.items)
        assertTrue(board.undo())
        assertTrue(board.items.isEmpty())
        assertFalse(board.canUndo)
    }

    @Test
    fun `undo with nothing drawn does nothing`() {
        val board = Board()
        assertFalse(board.undo())
        assertTrue(board.items.isEmpty())
    }

    @Test
    fun `undo also takes back erasing`() {
        val board = Board()
        board.add(stroke())
        val eraser = StrokeBuilder(Chalk.BLACK, Camera(), Viewport(10, 10), 1f, 1.0, 1.0).build()
        board.add(eraser)
        board.undo()
        assertEquals(1, board.items.size)
        assertFalse(board.items.contains(eraser))
    }

    @Test
    fun `home goes back to the origin, unzoomed and upright`() {
        val board = Board()
        board.camera = Camera(BigDecimal("1e300"), BigDecimal("-42.5"), -5000.0, 2.0)
        val strokes = board.items.toList()
        board.goHome()
        assertEquals(Camera(), board.camera)
        assertEquals(
            WorldPoint(BigDecimal.ZERO, BigDecimal.ZERO),
            board.camera.screenToWorld(50.0, 50.0, Viewport(100, 100)),
        )
        assertEquals("going home does not touch the drawing", strokes, board.items)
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

    private fun text(label: String) =
        TextItem(0, WorldPoint(BigDecimal.ZERO, BigDecimal.ZERO), 0.0, 0.0, 20f, label, 50f, 24f)

    @Test
    fun `replacing swaps items in one undoable step and keeps their depth`() {
        val board = Board()
        val below = stroke()
        val a = stroke()
        val b = stroke()
        val above = stroke()
        listOf(below, a, b, above).forEach(board::add)
        val word = text("hi")
        board.replace(listOf(a, b), word)
        assertEquals(listOf(below, word, above), board.items)
        assertTrue(board.undo())
        assertEquals(listOf(below, a, b, above), board.items)
    }

    @Test
    fun `replacing with nothing removes, and undo brings it back`() {
        val board = Board()
        val word = text("bye")
        board.add(stroke())
        board.add(word)
        board.replace(listOf(word), null)
        assertEquals(1, board.items.size)
        board.undo()
        assertSame(word, board.items.last())
    }

    @Test
    fun `undo walks back through strokes, text and edits in order`() {
        val board = Board()
        val first = text("one")
        board.add(first)
        board.add(stroke())
        val edited = first.withText("two", 60f, 24f)
        board.replace(listOf(first), edited)
        assertSame(edited, board.items[0])
        board.undo()
        assertSame(first, board.items[0])
        board.undo()
        assertEquals(listOf<Item>(first), board.items)
        board.undo()
        assertTrue(board.items.isEmpty())
        assertFalse(board.canUndo)
    }

    @Test
    fun `thickness stays within the picker's range`() {
        val board = Board()
        board.thickness = 100f
        assertEquals(Board.MAX_THICKNESS, board.thickness, 0f)
        assertEquals(1f, board.thicknessFraction, 1e-6f)
        board.thickness = 0f
        assertEquals(Board.MIN_THICKNESS, board.thickness, 0f)
        assertEquals(0f, board.thicknessFraction, 1e-6f)
    }

    @Test
    fun `text boxes know where they are tapped`() {
        val word = text("hi")
        assertTrue(word.contains(10.0, 10.0))
        assertFalse(word.contains(60.0, 10.0))
        assertTrue(word.contains(52.0, 10.0, slop = 3.0))
        assertEquals(Math.hypot(50.0, 24.0).toFloat(), word.radius, 1e-4f)
    }
}
