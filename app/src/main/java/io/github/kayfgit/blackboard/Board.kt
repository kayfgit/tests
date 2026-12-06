package io.github.kayfgit.blackboard

/** What one finger does on the board. */
enum class Tool {
    /** Draw with the current chalk. */
    DRAW,

    /** Move the board around without drawing. */
    PAN,
}

/** Everything on the board and the state of the tools; kept across activity recreation. */
class Board {
    val strokes: MutableList<Stroke> = ArrayList()
    var camera: Camera = Camera()
    var color: Int = Chalk.colors.first()
    var tool: Tool = Tool.DRAW

    /** Whether the toolbar is shown. */
    var toolsVisible: Boolean = true

    val canUndo: Boolean get() = strokes.isNotEmpty()

    /** Takes back the last stroke (drawn or erased). Returns false if there was nothing to undo. */
    fun undo(): Boolean {
        if (strokes.isEmpty()) return false
        strokes.removeAt(strokes.lastIndex)
        return true
    }

    /** Back to where the board starts: the origin, unzoomed and upright. */
    fun goHome() {
        camera = Camera()
    }
}
