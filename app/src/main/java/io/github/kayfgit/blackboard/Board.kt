package io.github.kayfgit.blackboard

import kotlin.math.ln

/** What one finger does on the board. */
enum class Tool {
    /** Draw with the current chalk. */
    DRAW,

    /** Move the board around without drawing. */
    PAN,

    /** Tap to type; write by hand and it turns into text. */
    TEXT,
}

/** Everything on the board and the state of the tools; kept across activity recreation. */
class Board {
    private val content = ArrayList<Item>()
    private val history = ArrayList<Change>()

    /** Strokes and text, bottom to top. */
    val items: List<Item> get() = content

    var camera: Camera = Camera()
    var color: Int = Chalk.colors.first()
    var tool: Tool = Tool.DRAW

    /** Half the chalk width in dp; text size follows it too. */
    var thickness: Float = DEFAULT_THICKNESS
        set(value) {
            field = value.coerceIn(MIN_THICKNESS, MAX_THICKNESS)
        }

    /** Thickness as 0..1 along the picker's (logarithmic) scale. */
    val thicknessFraction: Float
        get() = (ln(thickness / MIN_THICKNESS) / ln(MAX_THICKNESS / MIN_THICKNESS)).coerceIn(0f, 1f)

    /** Whether the toolbar is shown. */
    var toolsVisible: Boolean = true

    val canUndo: Boolean get() = history.isNotEmpty()

    fun add(item: Item) {
        content += item
        history += Change(removed = emptyList(), added = item)
    }

    /**
     * Swaps [old] items for [new] (or just removes them when [new] is null) as one undoable step.
     * [new] takes the place of the lowest removed item, so edited text stays at the same depth.
     */
    fun replace(old: Collection<Item>, new: Item?) {
        val removed = content.withIndex().filter { (_, item) -> old.any { it === item } }.map { it.index to it.value }
        if (removed.isEmpty() && new == null) return
        for ((index, _) in removed.asReversed()) content.removeAt(index)
        if (new != null) content.add(removed.firstOrNull()?.first ?: content.size, new)
        history += Change(removed, new)
    }

    /** Takes back the last change: a stroke, a text, an edit or a conversion. False if there was none. */
    fun undo(): Boolean {
        val change = history.removeLastOrNull() ?: return false
        change.added?.let { added -> content.removeAt(content.indexOfFirst { it === added }) }
        for ((index, item) in change.removed) content.add(index, item)
        return true
    }

    /** Back to where the board starts: the origin, unzoomed and upright. */
    fun goHome() {
        camera = Camera()
    }

    /** One undoable step: items removed (with where they were) and the item added. */
    private class Change(val removed: List<Pair<Int, Item>>, val added: Item?)

    companion object {
        const val DEFAULT_THICKNESS = 2.5f
        const val MIN_THICKNESS = 0.75f
        const val MAX_THICKNESS = 16f
    }
}
