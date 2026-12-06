package io.github.kayfgit.blackboard

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.math.BigDecimal
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.util.IdentityHashMap

/** Saved data that can't be read: damaged, cut short, or from a newer version of the app. */
class UnreadableBoardException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * The board's file format: a compact binary encoding of a [Board.Snapshot].
 *
 * ```
 * "BBRD" version:int
 * camera: centerX:str centerY:str zoomLog2:double rotation:double
 * color:int thickness:float toolsVisible:byte
 * itemCount:int, then per item:
 *   0 (stroke): color:int anchorX:str anchorY:str zoomLog2:double halfWidth:float floatCount:int floats
 *   1 (text):   color:int anchorX:str anchorY:str zoomLog2:double rotation:double size:float
 *               text:str width:float height:float
 * boardCount:int itemIndex:int*            (what is on the board, bottom to top)
 * stepCount:int, then per undo step:
 *   addedIndex:int (-1 for none) removedCount:int (position:int itemIndex:int)*
 * ```
 * Big-endian; str is a byte count and UTF-8. Items are stored once and referred to by index, so
 * the undo steps keep pointing at the very items on the board.
 */
object BoardStore {
    /** Undo steps kept when saving; older ones are dropped so the file can't grow without end. */
    const val MAX_STEPS = 1000

    private const val MAGIC = 0x42425244 // "BBRD"
    private const val VERSION = 1
    private const val STROKE: Byte = 0
    private const val TEXT: Byte = 1

    fun encode(snapshot: Board.Snapshot): ByteArray {
        // Every item the board or an undo step refers to, each once.
        val index = IdentityHashMap<Item, Int>()
        val items = ArrayList<Item>()
        fun refer(item: Item) = index.getOrPut(item) {
            items += item
            items.size - 1
        }
        snapshot.items.forEach(::refer)
        for (step in snapshot.steps) {
            step.added?.let(::refer)
            step.removed.forEach { refer(it.second) }
        }

        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            fun string(value: String) {
                val utf8 = value.toByteArray(Charsets.UTF_8)
                out.writeInt(utf8.size)
                out.write(utf8)
            }
            out.writeInt(MAGIC)
            out.writeInt(VERSION)
            with(snapshot.camera) {
                string(centerX.toString())
                string(centerY.toString())
                out.writeDouble(zoomLog2)
                out.writeDouble(rotation)
            }
            out.writeInt(snapshot.color)
            out.writeFloat(snapshot.thickness)
            out.writeBoolean(snapshot.toolsVisible)
            out.writeInt(items.size)
            for (item in items) {
                out.writeByte(if (item is Stroke) STROKE.toInt() else TEXT.toInt())
                out.writeInt(item.color)
                string(item.anchor.x.toString())
                string(item.anchor.y.toString())
                out.writeDouble(item.zoomLog2)
                when (item) {
                    is Stroke -> {
                        out.writeFloat(item.halfWidth)
                        out.writeInt(item.points.size)
                        val buffer = ByteBuffer.allocate(item.points.size * Float.SIZE_BYTES)
                        buffer.asFloatBuffer().put(item.points)
                        out.write(buffer.array())
                    }
                    is TextItem -> {
                        out.writeDouble(item.rotation)
                        out.writeFloat(item.size)
                        string(item.text)
                        out.writeFloat(item.width)
                        out.writeFloat(item.height)
                    }
                }
            }
            out.writeInt(snapshot.items.size)
            snapshot.items.forEach { out.writeInt(index.getValue(it)) }
            out.writeInt(snapshot.steps.size)
            for (step in snapshot.steps) {
                out.writeInt(step.added?.let(index::getValue) ?: -1)
                out.writeInt(step.removed.size)
                for ((position, item) in step.removed) {
                    out.writeInt(position)
                    out.writeInt(index.getValue(item))
                }
            }
        }
        return bytes.toByteArray()
    }

    fun decode(bytes: ByteArray): Board.Snapshot {
        try {
            return read(ByteBuffer.wrap(bytes))
        } catch (e: BufferUnderflowException) {
            throw UnreadableBoardException("The saved board is cut short", e)
        } catch (e: IllegalArgumentException) {
            throw UnreadableBoardException("The saved board is damaged: ${e.message}", e)
        }
    }

    private fun read(buffer: ByteBuffer): Board.Snapshot {
        fun count(): Int = buffer.int.also { require(it in 0..buffer.remaining()) { "bad count $it" } }
        fun string(): String = String(ByteArray(count()).also { buffer.get(it) }, Charsets.UTF_8)
        fun decimal(): BigDecimal = BigDecimal(string())
        fun finite(value: Double) = value.also { require(it.isFinite()) { "bad number" } }
        fun finite(value: Float) = value.also { require(it.isFinite()) { "bad number" } }

        if (buffer.int != MAGIC) throw UnreadableBoardException("Not a saved board")
        val version = buffer.int
        if (version != VERSION) throw UnreadableBoardException("Saved by a newer version of the app ($version)")
        val camera = Camera(decimal(), decimal(), finite(buffer.double), finite(buffer.double))
        val color = buffer.int
        val thickness = finite(buffer.float)
        val toolsVisible = buffer.get() != 0.toByte()
        val items = List(count()) {
            val type = buffer.get()
            val itemColor = buffer.int
            val anchor = WorldPoint(decimal(), decimal())
            val zoomLog2 = finite(buffer.double)
            when (type) {
                STROKE -> {
                    val halfWidth = finite(buffer.float)
                    val n = count()
                    require(n.toLong() * Float.SIZE_BYTES <= buffer.remaining()) { "bad stroke" }
                    val points = FloatArray(n)
                    buffer.asFloatBuffer().get(points)
                    buffer.position(buffer.position() + n * Float.SIZE_BYTES)
                    require(points.all { it.isFinite() }) { "bad stroke point" }
                    Stroke(itemColor, anchor, zoomLog2, halfWidth, points)
                }
                TEXT -> TextItem(
                    itemColor,
                    anchor,
                    zoomLog2,
                    rotation = finite(buffer.double),
                    size = finite(buffer.float),
                    text = string(),
                    width = finite(buffer.float),
                    height = finite(buffer.float),
                )
                else -> throw IllegalArgumentException("unknown item $type")
            }
        }
        fun item(i: Int): Item = items.getOrNull(i) ?: throw IllegalArgumentException("bad item $i")
        val onBoard = List(count()) { item(buffer.int) }
        require(onBoard.distinct().size == onBoard.size) { "an item is on the board twice" }
        val steps = List(count()) {
            val added = buffer.int.let { if (it == -1) null else item(it) }
            val removed = List(count()) { buffer.int to item(buffer.int) }
            Board.Step(removed, added)
        }
        require(!buffer.hasRemaining()) { "unexpected data at the end" }
        return Board.Snapshot(
            onBoard,
            if (undoable(onBoard, steps)) steps else emptyList(),
            camera,
            color,
            thickness,
            toolsVisible,
        )
    }

    /** Whether undoing every step, newest first, works; if not, the history is dropped, never the drawing. */
    private fun undoable(items: List<Item>, steps: List<Board.Step>): Boolean {
        val content = ArrayList(items)
        for (step in steps.asReversed()) {
            step.added?.let { added ->
                val at = content.indexOfFirst { it === added }
                if (at < 0) return false
                content.removeAt(at)
            }
            for ((position, item) in step.removed) {
                if (position !in 0..content.size || content.any { it === item }) return false
                content.add(position, item)
            }
        }
        return true
    }
}
