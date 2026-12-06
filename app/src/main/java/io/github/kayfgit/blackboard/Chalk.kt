package io.github.kayfgit.blackboard

/** The chalk box. Black last: drawing with it works as an eraser. */
object Chalk {
    val colors: List<Int> = listOf(
        0xFFF5F5F0.toInt(),
        0xFFFFE066.toInt(),
        0xFFFF9F43.toInt(),
        0xFFFF6B6B.toInt(),
        0xFFFF8FD8.toInt(),
        0xFFB18CFF.toInt(),
        0xFF5CC8FF.toInt(),
        0xFF7BE495.toInt(),
        0xFF000000.toInt(),
    )

    /** Spoken names of [colors], for screen readers. */
    val names: List<Int> = listOf(
        R.string.chalk_white,
        R.string.chalk_yellow,
        R.string.chalk_orange,
        R.string.chalk_red,
        R.string.chalk_pink,
        R.string.chalk_purple,
        R.string.chalk_blue,
        R.string.chalk_green,
        R.string.chalk_eraser,
    )

    const val BLACK = 0xFF000000.toInt()
}
