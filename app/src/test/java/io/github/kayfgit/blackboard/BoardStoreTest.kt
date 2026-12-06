package io.github.kayfgit.blackboard

import java.math.BigDecimal
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardStoreTest {
    private val deep = WorldPoint(
        BigDecimal("0.25").add(BigDecimal.ONE.movePointLeft(1500)),
        BigDecimal("-7.125").subtract(BigDecimal("3").movePointLeft(1499)),
    )

    private fun stroke(color: Int = Chalk.colors[2], anchor: WorldPoint = deep, zoom: Double = 4982.5) =
        Stroke(color, anchor, zoom, 3.75f, floatArrayOf(0f, 0f, 1.5f, -2.25f, 1e-7f, 3.4e38f))

    private fun text(content: String = "Héllo, 世界 👋\nline two") = TextItem(
        Chalk.colors[1],
        WorldPoint(BigDecimal("12"), BigDecimal("-3.5")),
        -17.0,
        1.25,
        40f,
        content,
        120.5f,
        96f,
    )

    private fun roundTrip(board: Board): Board = Board.from(BoardStore.decode(BoardStore.encode(board.snapshot())))

    private fun assertSameItem(expected: Item, actual: Item) {
        assertEquals(expected.javaClass, actual.javaClass)
        assertEquals(expected.color, actual.color)
        assertEquals(expected.anchor, actual.anchor)
        assertEquals(expected.zoomLog2, actual.zoomLog2, 0.0)
        assertEquals(expected.rotation, actual.rotation, 0.0)
        when (expected) {
            is Stroke -> {
                actual as Stroke
                assertEquals(expected.halfWidth, actual.halfWidth, 0f)
                assertArrayEquals(expected.points, actual.points, 0f)
            }
            is TextItem -> {
                actual as TextItem
                assertEquals(expected.text, actual.text)
                assertEquals(expected.size, actual.size, 0f)
                assertEquals(expected.width, actual.width, 0f)
                assertEquals(expected.height, actual.height, 0f)
            }
        }
    }

    @Test
    fun `an empty board comes back empty`() {
        val board = roundTrip(Board())
        assertTrue(board.items.isEmpty())
        assertFalse(board.canUndo)
        assertEquals(Camera(), board.camera)
    }

    @Test
    fun `strokes, text and the tools come back exactly`() {
        val board = Board().apply {
            add(stroke())
            add(text())
            add(stroke(Chalk.BLACK, WorldPoint(BigDecimal.ZERO, BigDecimal.ONE), 0.0))
            camera = Camera(deep.x, deep.y, 4990.25, -2.5)
            color = Chalk.colors[5]
            thickness = 7.5f
            toolsVisible = false
            tool = Tool.TEXT
        }
        val back = roundTrip(board)
        assertEquals(3, back.items.size)
        board.items.zip(back.items).forEach { (a, b) -> assertSameItem(a, b) }
        assertEquals(board.camera, back.camera)
        assertEquals(Chalk.colors[5], back.color)
        assertEquals(7.5f, back.thickness, 0f)
        assertFalse(back.toolsVisible)
        assertEquals("the board opens ready to draw", Tool.DRAW, back.tool)
    }

    @Test
    fun `undo keeps working after a reload, all the way back`() {
        val first = stroke()
        val hello = text("Helo")
        val board = Board().apply {
            add(first)
            add(hello)
            replace(listOf(hello), hello.withText("Hello", 100f, 40f)) // an edit
            add(stroke(Chalk.colors[3]))
            replace(listOf(items.last()), null) // a removal
        }
        val back = roundTrip(board)
        assertEquals(listOf("Hello"), back.items.filterIsInstance<TextItem>().map { it.text })
        assertTrue(back.undo()) // the removal
        assertEquals(3, back.items.size)
        assertTrue(back.undo()) // the stroke added
        assertTrue(back.undo()) // the edit
        assertEquals("Helo", (back.items[1] as TextItem).text)
        assertTrue(back.undo())
        assertTrue(back.undo())
        assertTrue(back.items.isEmpty())
        assertFalse(back.undo())
    }

    @Test
    fun `items shared by the board and the undo history stay one item`() {
        val board = Board().apply { add(text()) }
        val snapshot = BoardStore.decode(BoardStore.encode(board.snapshot()))
        assertSame(snapshot.items.single(), snapshot.steps.single().added)
    }

    @Test
    fun `only the most recent undo steps are kept`() {
        val board = Board()
        repeat(BoardStore.MAX_STEPS + 50) { board.add(stroke(zoom = it.toDouble())) }
        val back = Board.from(BoardStore.decode(BoardStore.encode(board.snapshot(BoardStore.MAX_STEPS))))
        assertEquals(BoardStore.MAX_STEPS + 50, back.items.size)
        repeat(BoardStore.MAX_STEPS) { assertTrue(back.undo()) }
        assertFalse(back.undo())
        assertEquals("the oldest strokes stay", 50, back.items.size)
    }

    @Test
    fun `a history that doesn't fit the drawing is dropped, never the drawing`() {
        val kept = stroke()
        val stranger = stroke(Chalk.colors[4])
        val broken = Board.Snapshot(
            items = listOf(kept),
            steps = listOf(Board.Step(removed = emptyList(), added = stranger)),
            camera = Camera(),
            color = Chalk.colors[0],
            thickness = 2.5f,
            toolsVisible = true,
        )
        val back = BoardStore.decode(BoardStore.encode(broken))
        assertEquals(1, back.items.size)
        assertTrue(back.steps.isEmpty())
    }

    @Test
    fun `damaged or foreign files are refused, not half read`() {
        val good = BoardStore.encode(
            Board().apply {
                add(stroke())
                add(text())
            }.snapshot(),
        )
        assertThrows(UnreadableBoardException::class.java) { BoardStore.decode(ByteArray(0)) }
        assertThrows(UnreadableBoardException::class.java) { BoardStore.decode("hello there".toByteArray()) }
        for (cut in listOf(4, 8, 20, good.size / 2, good.size - 1)) {
            assertThrows("cut at $cut", UnreadableBoardException::class.java) { BoardStore.decode(good.copyOf(cut)) }
        }
        assertThrows(UnreadableBoardException::class.java) { BoardStore.decode(good + byteArrayOf(0)) }
        val newer = good.copyOf().also { it[7] = 2 }
        val error = assertThrows(UnreadableBoardException::class.java) { BoardStore.decode(newer) }
        assertTrue(error.message!!.contains("newer"))
    }

    @Test
    fun `every byte flipped is caught or harmless`() {
        val good = BoardStore.encode(
            Board().apply {
                add(stroke())
                add(text("Hi"))
            }.snapshot(),
        )
        for (i in good.indices) {
            val bad = good.copyOf().also { it[i] = (it[i].toInt() xor 0x5A).toByte() }
            try {
                Board.from(BoardStore.decode(bad)).undo()
            } catch (_: UnreadableBoardException) {
                // Refused cleanly: fine.
            }
        }
    }

    @Test
    fun `the board says when its content changes`() {
        var changes = 0
        val board = Board().apply { onChanged = { changes++ } }
        board.add(stroke())
        board.replace(board.items, null)
        board.undo()
        assertEquals(3, changes)
        board.camera = Camera(zoomLog2 = 3.0)
        board.color = Chalk.colors[2]
        assertEquals("camera and color are saved when leaving, not on every frame", 3, changes)
    }
}
