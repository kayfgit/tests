package io.github.kayfgit.blackboard

/** Everything on the board: the strokes, where it is viewed from and the chalk in hand. */
class Board {
    val strokes: MutableList<Stroke> = ArrayList()
    var camera: Camera = Camera()
    var color: Int = Chalk.colors.first()
}

/** The chalk box. Black last: drawing with it works as an eraser. */
object Chalk {
    val colors: List<Int> = listOf(
        0xFFF5F5F0.toInt(), // white
        0xFFFFE066.toInt(), // yellow
        0xFFFF9F43.toInt(), // orange
        0xFFFF6B6B.toInt(), // red
        0xFFFF8FD8.toInt(), // pink
        0xFFB18CFF.toInt(), // purple
        0xFF5CC8FF.toInt(), // blue
        0xFF7BE495.toInt(), // green
        0xFF000000.toInt(), // black (eraser)
    )
}
